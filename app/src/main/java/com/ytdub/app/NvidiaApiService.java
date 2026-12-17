package com.ytdub.app;

import org.json.JSONArray;
import org.json.JSONObject;
import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** NVIDIA's OpenAI-compatible catalog and chat API. No audio/video is uploaded. */
final class NvidiaApiService {
    private static final String BASE="https://integrate.api.nvidia.com/v1";
    private final String key;
    NvidiaApiService(String key) { this.key=key; }
    static final class Result {
        final String text; final long millis; final String usage;
        Result(String text,long millis,String usage) {this.text=text;this.millis=millis;this.usage=usage;}
    }
    List<String> models() throws Exception {
        JSONObject json=new JSONObject(request("/models",null)); JSONArray data=json.getJSONArray("data");
        List<String> result=new ArrayList<>();
        for(int i=0;i<data.length();i++) {String id=data.getJSONObject(i).optString("id"); if(!id.isEmpty())result.add(id);}
        Collections.sort(result); return result;
    }
    static String suggestChatModel(List<String> models) {
        String fallback="";for(String id:models){String name=id.toLowerCase(Locale.ROOT);if((name.contains("instruct")||name.contains("chat"))&&!name.contains("guard")&&!name.contains("embed")&&!name.contains("rerank")){if(name.startsWith("nvidia/"))return id;if(fallback.isEmpty())fallback=id;}}return fallback;
    }
    Result translate(String model,String language,String text) throws Exception {
        JSONArray messages=new JSONArray();
        messages.put(new JSONObject().put("role","system").put("content","You are a translator. Translate the user's text into the requested language. Preserve line breaks and meaning. Return only the translation, without explanation."));
        messages.put(new JSONObject().put("role","user").put("content","Target language: "+language+"\n\nText:\n"+text));
        JSONObject body=new JSONObject().put("model",model).put("messages",messages).put("temperature",0.2).put("max_tokens",4096).put("stream",false);
        long start=System.nanoTime(); JSONObject response=new JSONObject(request("/chat/completions",body));
        long elapsed=(System.nanoTime()-start)/1000000;
        JSONObject choice=response.getJSONArray("choices").getJSONObject(0);
        if("length".equals(choice.optString("finish_reason"))) throw new IOException("Translation was truncated. Try a shorter transcript.");
        String output=choice.getJSONObject("message").optString("content","").trim();
        if(output.isEmpty()) throw new IOException("The selected model returned no translation. Try another chat model.");
        return new Result(output,elapsed,response.optJSONObject("usage")==null?"not reported":response.optJSONObject("usage").toString());
    }
    private String request(String path,JSONObject body) throws Exception {
        for(int attempt=0;attempt<4;attempt++) {
            HttpURLConnection conn=(HttpURLConnection)new URL(BASE+path).openConnection();
            conn.setConnectTimeout(15000); conn.setReadTimeout(90000); conn.setInstanceFollowRedirects(false);
            conn.setRequestProperty("Authorization","Bearer "+key); conn.setRequestProperty("Accept","application/json");
            try {
                if(body!=null) {conn.setRequestMethod("POST");conn.setDoOutput(true);conn.setRequestProperty("Content-Type","application/json"); try(OutputStream out=conn.getOutputStream()) {out.write(body.toString().getBytes(StandardCharsets.UTF_8));}}
                int code=conn.getResponseCode();
                if(code==429||code==500||code==502||code==503||code==504) { if(attempt<3) { Thread.sleep(RetryPolicy.delayMillis(attempt,conn.getHeaderField("Retry-After"))); continue; } }
                if(code<200||code>=300) throw new IOException("NVIDIA returned HTTP "+code+(code==401?" (check your key)":code==429?" (rate limit)":". The selected model may not be available to your account."));
                try(InputStream in=conn.getInputStream(); ByteArrayOutputStream out=new ByteArrayOutputStream()) {byte[] b=new byte[8192];int n,total=0;while((n=in.read(b))!=-1){total+=n;if(total>4*1024*1024)throw new IOException("Response too large");out.write(b,0,n);}return out.toString("UTF-8");}
            } catch(IOException e){if(attempt>=3||!RetryPolicy.transientNetwork(e))throw e;Thread.sleep(RetryPolicy.delayMillis(attempt,null));} finally {conn.disconnect();}
        }
        throw new IOException("NVIDIA request failed after retries.");
    }
}
