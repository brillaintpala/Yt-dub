package com.ytdub.app;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Locale;
import java.util.concurrent.*;

/** Loopback-only, capability-protected, single-resource HTTP server for seekable media. */
final class LocalMediaServer implements AutoCloseable {
    interface Source { Handle open() throws IOException; String mime(); }
    interface Handle extends AutoCloseable { long length() throws IOException; void seek(long position) throws IOException; int read(byte[] b,int off,int len) throws IOException; void close() throws IOException; }
    static final class Range {
        final long start,end;
        Range(long start,long end){this.start=start;this.end=end;}
        static Range parse(String header,long size) {
            if(size<=0||header==null||!header.startsWith("bytes=")||header.indexOf(',')>=0)throw new IllegalArgumentException();
            String spec=header.substring(6).trim(); int dash=spec.indexOf('-'); if(dash<0||spec.indexOf('-',dash+1)>=0)throw new IllegalArgumentException();
            String a=spec.substring(0,dash).trim(),b=spec.substring(dash+1).trim();
            try {
                if(a.isEmpty()){long suffix=Long.parseLong(b);if(suffix<=0)throw new IllegalArgumentException();return new Range(Math.max(0,size-suffix),size-1);}
                long start=Long.parseLong(a);if(start<0||start>=size)throw new IllegalArgumentException();long end=b.isEmpty()?size-1:Long.parseLong(b);if(end<start)throw new IllegalArgumentException();return new Range(start,Math.min(size-1,end));
            } catch(NumberFormatException e){throw new IllegalArgumentException();}
        }
    }
    private final Source source;
    private final ServerSocket server;
    private final Thread acceptor;
    private final ThreadPoolExecutor clients=new ThreadPoolExecutor(0,4,30,TimeUnit.SECONDS,new SynchronousQueue<>(),r->{Thread t=new Thread(r,"media-client");t.setDaemon(true);return t;});
    private final String token;
    LocalMediaServer(Source source) throws IOException {
        this.source=source;
        try(Handle h=source.open()){if(h.length()<0)throw new IOException("Media length is unknown");h.seek(0);}
        byte[] bytes=new byte[24];new SecureRandom().nextBytes(bytes);StringBuilder t=new StringBuilder();for(byte b:bytes)t.append(String.format(Locale.ROOT,"%02x",b&255));token=t.toString();
        server=new ServerSocket();server.bind(new InetSocketAddress(InetAddress.getByName("127.0.0.1"),0),8);
        acceptor=new Thread(()->{while(!server.isClosed())try{Socket socket=server.accept();try{clients.execute(()->handle(socket));}catch(RejectedExecutionException e){socket.close();}}catch(IOException ignored){break;}},"media-listener");acceptor.setDaemon(true);acceptor.start();
    }
    String url(){return "http://127.0.0.1:"+server.getLocalPort()+"/"+token;}
    private void handle(Socket socket) {
        try(Socket s=socket){s.setSoTimeout(10000);InputStream in=s.getInputStream();OutputStream out=s.getOutputStream();
            String request=line(in);String[] parts=request.split(" ");if(parts.length!=3){error(out,400,"Bad Request",null);return;}
            if(!parts[1].equals("/"+token)){error(out,404,"Not Found",null);return;}
            boolean head=parts[0].equals("HEAD");if(!head&&!parts[0].equals("GET")){error(out,405,"Method Not Allowed","Allow: GET, HEAD\r\n");return;}
            String range=null;int total=request.length();while(true){String h=line(in);total+=h.length();if(total>16384)throw new IOException("Headers too large");if(h.isEmpty())break;int colon=h.indexOf(':');if(colon>0 && h.substring(0,colon).trim().equalsIgnoreCase("Range")){if(range!=null){error(out,400,"Bad Request",null);return;}range=h.substring(colon+1).trim();}}
            try(Handle h=source.open()){
                long size=h.length(),start=0,end=size-1;if(size<0)throw new IOException("Unknown size");
                if(range!=null){try{Range r=Range.parse(range,size);start=r.start;end=r.end;}catch(IllegalArgumentException e){error(out,416,"Range Not Satisfiable","Content-Range: bytes */"+size+"\r\n");return;}}
                long length=size==0?0:end-start+1;h.seek(start);
                String mime=source.mime();if(mime==null||!mime.matches("[a-zA-Z0-9.+-]+/[a-zA-Z0-9.+-]+"))mime="application/octet-stream";
                String headers="HTTP/1.1 "+(range==null?"200 OK":"206 Partial Content")+"\r\nContent-Type: "+mime+"\r\nContent-Length: "+length+"\r\nAccept-Ranges: bytes\r\n"+(range==null?"":"Content-Range: bytes "+start+"-"+end+"/"+size+"\r\n")+"Cache-Control: no-store\r\nX-Content-Type-Options: nosniff\r\nConnection: close\r\n\r\n";
                out.write(headers.getBytes(StandardCharsets.US_ASCII));if(head)return;byte[] buffer=new byte[65536];long remain=length;while(remain>0){int n=h.read(buffer,0,(int)Math.min(buffer.length,remain));if(n<0)break;if(n==0)continue;out.write(buffer,0,n);remain-=n;}out.flush();
            }
        }catch(Exception ignored){}
    }
    private static String line(InputStream in) throws IOException {ByteArrayOutputStream b=new ByteArrayOutputStream();int c;while((c=in.read())!=-1){if(c=='\n')break;if(c!='\r')b.write(c);if(b.size()>8192)throw new IOException("Header line too long");}if(c<0)throw new EOFException();return b.toString("US-ASCII");}
    private static void error(OutputStream out,int code,String message,String extra)throws IOException {out.write(("HTTP/1.1 "+code+" "+message+"\r\n"+(extra==null?"":extra)+"Content-Length: 0\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));out.flush();}
    @Override public void close(){try{server.close();}catch(IOException ignored){}clients.shutdownNow();}
}
