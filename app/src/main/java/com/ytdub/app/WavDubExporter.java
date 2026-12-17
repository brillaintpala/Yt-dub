package com.ytdub.app;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.List;

/** Streams timed PCM WAV cues into one WAV, inserting silence and fitting each cue. */
final class WavDubExporter {
    static final class Segment {final long start,end;final File file;Segment(long start,long end,File file){this.start=start;this.end=end;this.file=file;}}
    private static final class Wave {final File file;final long offset,bytes;final int rate,channels;Wave(File f,long o,long b,int r,int c){file=f;offset=o;bytes=b;rate=r;channels=c;}}
    private static int le16(RandomAccessFile in)throws IOException{return in.readUnsignedByte()|(in.readUnsignedByte()<<8);}
    private static long le32(RandomAccessFile in)throws IOException{return ((long)in.readUnsignedByte())|((long)in.readUnsignedByte()<<8)|((long)in.readUnsignedByte()<<16)|((long)in.readUnsignedByte()<<24);}
    private static String four(RandomAccessFile in)throws IOException{byte[] b=new byte[4];in.readFully(b);return new String(b,StandardCharsets.US_ASCII);}
    private static Wave inspect(File file)throws IOException {
        try(RandomAccessFile in=new RandomAccessFile(file,"r")){
            if(!four(in).equals("RIFF")){throw new IOException("Generated audio is not a WAV file");}le32(in);if(!four(in).equals("WAVE"))throw new IOException("Generated audio is not a WAV file");
            int format=0,channels=0,rate=0,bits=0;long offset=-1,bytes=-1;
            while(in.getFilePointer()+8<=in.length()){
                String id=four(in);long len=le32(in),at=in.getFilePointer();if(len>in.length()-at)throw new IOException("Invalid WAV chunk");
                if(id.equals("fmt ")){if(len<16)throw new IOException("Invalid WAV format");format=le16(in);channels=le16(in);rate=(int)le32(in);le32(in);le16(in);bits=le16(in);}
                else if(id.equals("data")){offset=at;bytes=len;}
                long next=at+len+(len&1);if(next>in.length())break;in.seek(next);
            }
            if(format!=1||bits!=16||channels<1||channels>2||rate<8000||rate>192000||offset<0||bytes%(channels*2)!=0)throw new IOException("Export supports 16-bit mono/stereo PCM WAV speech only");
            return new Wave(file,offset,bytes,rate,channels);
        }
    }
    static void export(List<Segment> segments,OutputStream out)throws IOException {
        if(segments.isEmpty())throw new IOException("No timed speech to export");Wave first=inspect(segments.get(0).file);int frameBytes=first.channels*2;long endMs=0,previous=0;
        for(Segment segment:segments){if(segment.start<previous||segment.end<=segment.start)throw new IOException("Timed speech segments overlap or are invalid");Wave w=inspect(segment.file);if(w.rate!=first.rate||w.channels!=first.channels)throw new IOException("Speech segments have different WAV formats");previous=segment.end;endMs=segment.end;}
        long totalFrames=endMs*first.rate/1000;if(endMs>Integer.MAX_VALUE||totalFrames>0xffffffffL/frameBytes||totalFrames*frameBytes>0xffffffffL-36)throw new IOException("Dub is too long for WAV export");
        writeHeader(out,first.rate,first.channels,totalFrames*frameBytes);long position=0;byte[] zeros=new byte[8192];
        for(Segment segment:segments){Wave w=inspect(segment.file);long startFrame=segment.start*first.rate/1000,endFrame=segment.end*first.rate/1000;writeSilence(out,(startFrame-position)*frameBytes,zeros);position=startFrame;
            long inputFrames=w.bytes/frameBytes,slot=endFrame-startFrame;double factor=slot>0?Math.max(1d,Math.min(2d,(double)inputFrames/slot)):1d;long produced=Math.min(slot,(long)Math.ceil(inputFrames/factor));
            try(BufferedInputStream in=new BufferedInputStream(new FileInputStream(w.file))){skipFully(in,w.offset);long source=0;byte[] frame=new byte[frameBytes];for(long i=0;i<produced;i++){long desired=(long)(i*factor);if(desired>source){skipFully(in,(desired-source)*frameBytes);source=desired;}readFully(in,frame);out.write(frame);source++;}}
            position+=produced;
        }
        writeSilence(out,(totalFrames-position)*frameBytes,zeros);out.flush();
    }
    private static void skipFully(InputStream in,long count)throws IOException{while(count>0){long n=in.skip(count);if(n>0)count-=n;else if(in.read()<0)throw new EOFException();else count--;}}
    private static void readFully(InputStream in,byte[] data)throws IOException{int p=0;while(p<data.length){int n=in.read(data,p,data.length-p);if(n<0)throw new EOFException();p+=n;}}
    private static void writeSilence(OutputStream out,long count,byte[] zeros)throws IOException{if(count<0)throw new IOException("Overlapping speech");while(count>0){int n=(int)Math.min(zeros.length,count);out.write(zeros,0,n);count-=n;}}
    static void writeHeader(OutputStream out,int rate,int channels,long data)throws IOException {out.write("RIFF".getBytes(StandardCharsets.US_ASCII));little(out,36+data,4);out.write("WAVEfmt ".getBytes(StandardCharsets.US_ASCII));little(out,16,4);little(out,1,2);little(out,channels,2);little(out,rate,4);little(out,(long)rate*channels*2,4);little(out,channels*2,2);little(out,16,2);out.write("data".getBytes(StandardCharsets.US_ASCII));little(out,data,4);}
    private static void little(OutputStream out,long value,int count)throws IOException{for(int i=0;i<count;i++)out.write((int)((value >>> (i*8))&255));}
}
