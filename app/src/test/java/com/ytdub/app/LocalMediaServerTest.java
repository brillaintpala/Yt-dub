package com.ytdub.app;
import org.junit.Test;
import static org.junit.Assert.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;

public class LocalMediaServerTest {
    @Test public void rangeVariants() {
        assertEquals(5,LocalMediaServer.Range.parse("bytes=5-",10).start);
        assertEquals(9,LocalMediaServer.Range.parse("bytes=5-100",10).end);
        assertEquals(7,LocalMediaServer.Range.parse("bytes=-3",10).start);
    }
    @Test(expected=IllegalArgumentException.class) public void rejectsMultiRange(){LocalMediaServer.Range.parse("bytes=0-1,3-4",10);}
    @Test(expected=IllegalArgumentException.class) public void rejectsBeyondEnd(){LocalMediaServer.Range.parse("bytes=10-",10);}
    @Test public void servesOnlyAuthorizedRanges() throws Exception {
        byte[] payload="0123456789".getBytes(StandardCharsets.UTF_8);
        LocalMediaServer.Source source=new LocalMediaServer.Source(){public String mime(){return "video/mp4";} public LocalMediaServer.Handle open(){return new LocalMediaServer.Handle(){int p;public long length(){return payload.length;}public void seek(long n){p=(int)n;}public int read(byte[] b,int off,int len){if(p==payload.length)return -1;int n=Math.min(len,payload.length-p);System.arraycopy(payload,p,b,off,n);p+=n;return n;}public void close(){}};}};
        try(LocalMediaServer server=new LocalMediaServer(source)) {
            HttpURLConnection c=(HttpURLConnection)new URL(server.url()).openConnection();c.setRequestProperty("Range","bytes=2-5"); assertEquals(206,c.getResponseCode());assertEquals("bytes 2-5/10",c.getHeaderField("Content-Range")); byte[] result=new byte[4];try(InputStream in=c.getInputStream()){assertEquals(4,in.read(result));}assertEquals("2345",new String(result,StandardCharsets.UTF_8));c.disconnect();
            HttpURLConnection invalid=(HttpURLConnection)new URL(server.url()).openConnection();invalid.setRequestProperty("Range","bytes=99-");assertEquals(416,invalid.getResponseCode());invalid.disconnect();
            URL u=new URL(server.url());HttpURLConnection unauthorized=(HttpURLConnection)new URL("http://127.0.0.1:"+u.getPort()+"/wrong").openConnection();assertEquals(404,unauthorized.getResponseCode());unauthorized.disconnect();
        }
    }
}
