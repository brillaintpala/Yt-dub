package com.ytdub.app;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.json.*;

/** NVIDIA-hosted Magpie endpoint documented at build.nvidia.com/nvidia/magpie-tts-multilingual/api. */
final class NvidiaSpeechService {
    private static final String BASE="https://877104f7-e885-42b9-8de8-f6e4c6303969.invocation.api.nvcf.nvidia.com/v1/audio/";
    private final String key;
    NvidiaSpeechService(String key){this.key=key;}
    List<String> voices() throws Exception {
        JSONObject json=new JSONObject(new String(request("list_voices",null,512*1024),StandardCharsets.UTF_8));List<String> voices=new ArrayList<>();
        Iterator<String> it=json.keys();while(it.hasNext()){JSONObject group=json.optJSONObject(it.next());if(group==null)continue;JSONArray a=group.optJSONArray("voices");if(a!=null)for(int i=0;i<a.length();i++){String voice=a.optString(i);if(!voice.isEmpty()&&!voices.contains(voice))voices.add(voice);}}
        Collections.sort(voices);return voices;
    }
    void synthesize(String text,String language,String voice,File file)throws Exception {
        if(text.isEmpty()||text.length()>1500)throw new IOException("A caption must contain 1–1500 characters.");
        Map<String,String> fields=new LinkedHashMap<>();fields.put("text",text);fields.put("language",language);fields.put("voice",voice);fields.put("encoding","LINEAR_PCM");fields.put("sample_rate_hz","22050");
        byte[] audio=request("synthesize",fields,8*1024*1024);if(audio.length<44||audio[0]!='R'||audio[1]!='I'||audio[2]!='F'||audio[3]!='F'||audio[8]!='W'||audio[9]!='A'||audio[10]!='V'||audio[11]!='E')throw new IOException("NVIDIA did not return WAV audio.");
        try(FileOutputStream out=new FileOutputStream(file)){out.write(audio);}
    }
    private byte[] request(String endpoint,Map<String,String> fields,int limit)throws Exception {
        for(int attempt=0;attempt<4;attempt++) {
            HttpURLConnection c=(HttpURLConnection)new URL(BASE+endpoint).openConnection();c.setConnectTimeout(15000);c.setReadTimeout(90000);c.setInstanceFollowRedirects(false);c.setRequestProperty("Authorization","Bearer "+key);
            try {
                if(fields!=null){String boundary="DubStudio"+UUID.randomUUID().toString().replace("-","");c.setRequestMethod("POST");c.setDoOutput(true);c.setRequestProperty("Content-Type","multipart/form-data; boundary="+boundary);
                    try(OutputStream out=c.getOutputStream()){for(Map.Entry<String,String> entry:fields.entrySet()){out.write(("--"+boundary+"\r\nContent-Disposition: form-data; name=\""+entry.getKey()+"\"\r\n\r\n").getBytes(StandardCharsets.UTF_8));out.write(entry.getValue().getBytes(StandardCharsets.UTF_8));out.write("\r\n".getBytes(StandardCharsets.UTF_8));}out.write(("--"+boundary+"--\r\n").getBytes(StandardCharsets.UTF_8));}}
                int code=c.getResponseCode();if((code==429||code==500||code==502||code==503||code==504)&&attempt<3){long delay=Math.min(8000,1000L<<attempt);String retry=c.getHeaderField("Retry-After");if(retry!=null)try{delay=Math.min(30000,Math.max(delay,Long.parseLong(retry)*1000));}catch(NumberFormatException ignored){}Thread.sleep(delay);continue;}
                if(code!=200)throw new IOException("NVIDIA speech HTTP "+code+(code==401?" (check API key)":code==429?" (rate limit)":" (check model availability, language and voice)"));
                try(InputStream in=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] b=new byte[8192];int n,total=0;while((n=in.read(b))!=-1){total+=n;if(total>limit)throw new IOException("NVIDIA response is too large");out.write(b,0,n);}return out.toByteArray();}
            }finally{c.disconnect();}
        } throw new IOException("NVIDIA speech request failed after retries");
    }
}
