package com.ytdub.app;

import org.json.JSONObject;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/** Public oEmbed metadata only. Does not access YouTube media streams. */
final class YouTubeMetadataService {
    static final class Metadata { final String id,title,author,thumbnail; Metadata(String id,String title,String author,String thumbnail){this.id=id;this.title=title;this.author=author;this.thumbnail=thumbnail;} }
    static String videoId(String value) {
        try {
            URI u=new URI(value);String host=u.getHost();if(!"https".equalsIgnoreCase(u.getScheme())||host==null||u.getUserInfo()!=null||u.getPort()!=-1)throw new IllegalArgumentException();host=host.toLowerCase(Locale.ROOT);
            String path=u.getPath(),id=null;
            if(host.equals("youtu.be")){if(path!=null&&path.matches("/[A-Za-z0-9_-]{11}/?"))id=path.substring(1,12);}
            else if(host.equals("youtube.com")||host.equals("www.youtube.com")||host.equals("m.youtube.com")){
                if("/watch".equals(path)){String query=u.getRawQuery();if(query!=null)for(String p:query.split("&")){String[] pair=p.split("=",2);if(pair.length==2&&pair[0].equals("v")){if(id!=null)throw new IllegalArgumentException();id=URLDecoder.decode(pair[1],"UTF-8");}}}
                else if(path!=null&&path.matches("/(shorts|embed|live)/[A-Za-z0-9_-]{11}/?")){String[] p=path.split("/");id=p[2];}
            }
            if(id==null||!id.matches("[A-Za-z0-9_-]{11}"))throw new IllegalArgumentException();return id;
        }catch(Exception e){throw new IllegalArgumentException("Enter a valid HTTPS YouTube video URL.");}
    }
    static Metadata fetch(String value) throws Exception {
        String id=videoId(value);String video="https://www.youtube.com/watch?v="+id;
        String url="https://www.youtube.com/oembed?format=json&url="+URLEncoder.encode(video,"UTF-8");
        HttpURLConnection c=(HttpURLConnection)new URL(url).openConnection();c.setInstanceFollowRedirects(false);c.setConnectTimeout(15000);c.setReadTimeout(15000);
        try {int code=c.getResponseCode();if(code!=200)throw new IOException("YouTube metadata returned HTTP "+code+". The video may be private, unavailable or restricted.");
            try(InputStream in=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] b=new byte[4096];int n,total=0;while((n=in.read(b))!=-1){total+=n;if(total>131072)throw new IOException("Metadata response too large");out.write(b,0,n);}JSONObject json=new JSONObject(out.toString("UTF-8"));return new Metadata(id,json.optString("title","Untitled video"),json.optString("author_name",""),json.optString("thumbnail_url",""));}
        }finally{c.disconnect();}
    }
    static byte[] thumbnail(String url)throws IOException {
        URL u=new URL(url);String host=u.getHost().toLowerCase(Locale.ROOT);if(!"https".equals(u.getProtocol())||!(host.equals("i.ytimg.com")||host.equals("img.youtube.com"))||u.getPort()!=-1||u.getUserInfo()!=null)throw new IOException("Untrusted thumbnail URL");
        HttpURLConnection c=(HttpURLConnection)u.openConnection();c.setInstanceFollowRedirects(false);c.setConnectTimeout(10000);c.setReadTimeout(10000);try {if(c.getResponseCode()!=200)throw new IOException("Thumbnail unavailable");try(InputStream in=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] b=new byte[8192];int n,total=0;while((n=in.read(b))!=-1){total+=n;if(total>2*1024*1024)throw new IOException("Thumbnail too large");out.write(b,0,n);}return out.toByteArray();}}finally{c.disconnect();}
    }
}
