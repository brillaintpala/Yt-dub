package com.ytdub.app;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.json.JSONObject;

/** Documented NVIDIA Parakeet HTTP endpoint, receiving short PCM WAV chunks only. */
final class NvidiaAsrService {
    private static final String URL="https://2b940e91-a70e-4483-a958-d50408b96589.invocation.api.nvcf.nvidia.com/v1/audio/transcriptions";
    private final String key,language;
    NvidiaAsrService(String key,String language){this.key=key;this.language=language;}
    String transcribe(byte[] pcm)throws Exception {
        byte[] wav=wav(pcm);
        for(int attempt=0;attempt<4;attempt++) {
            HttpURLConnection c=(HttpURLConnection)new URL(URL).openConnection();c.setConnectTimeout(15000);c.setReadTimeout(120000);c.setInstanceFollowRedirects(false);c.setRequestMethod("POST");c.setDoOutput(true);c.setRequestProperty("Authorization","Bearer "+key);
            String boundary="DubStudio"+UUID.randomUUID().toString().replace("-","");c.setRequestProperty("Content-Type","multipart/form-data; boundary="+boundary);
            try {
                try(OutputStream out=c.getOutputStream()){
                    out.write(("--"+boundary+"\r\nContent-Disposition: form-data; name=\"language\"\r\n\r\n"+language+"\r\n--"+boundary+"\r\nContent-Disposition: form-data; name=\"file\"; filename=\"audio.wav\"\r\nContent-Type: audio/wav\r\n\r\n").getBytes(StandardCharsets.UTF_8));out.write(wav);out.write(("\r\n--"+boundary+"--\r\n").getBytes(StandardCharsets.UTF_8));
                }
                int code=c.getResponseCode();if((code==429||code==500||code==502||code==503||code==504)&&attempt<3){long delay=Math.min(8000,1000L<<attempt);String retry=c.getHeaderField("Retry-After");if(retry!=null)try{delay=Math.min(30000,Math.max(delay,Long.parseLong(retry)*1000));}catch(NumberFormatException ignored){}Thread.sleep(delay);continue;}
                if(code!=200)throw new IOException("NVIDIA ASR HTTP "+code+(code==401?" (check API key)":code==429?" (rate limit)":" (check language and model access)"));
                try(InputStream in=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] b=new byte[4096];int n,total=0;while((n=in.read(b))!=-1){total+=n;if(total>1024*1024)throw new IOException("ASR response too large");out.write(b,0,n);}return new JSONObject(out.toString("UTF-8")).optString("text","").trim();}
            }finally{c.disconnect();}
        }throw new IOException("NVIDIA ASR request failed after retries");
    }
    static byte[] wav(byte[] pcm)throws IOException {
        ByteArrayOutputStream out=new ByteArrayOutputStream(pcm.length+44);DataOutputStream d=new DataOutputStream(out);d.writeBytes("RIFF");little(d,36+pcm.length,4);d.writeBytes("WAVEfmt ");little(d,16,4);little(d,1,2);little(d,1,2);little(d,16000,4);little(d,32000,4);little(d,2,2);little(d,16,2);d.writeBytes("data");little(d,pcm.length,4);d.write(pcm);return out.toByteArray();
    }
    private static void little(DataOutputStream out,int n,int bytes)throws IOException{for(int i=0;i<bytes;i++)out.write((n >>> (8*i))&255);}
}
