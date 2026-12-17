package com.ytdub.app;
import org.junit.Test;
import static org.junit.Assert.*;
import java.io.*;
import java.util.*;
public class WavDubExporterTest {
 @Test public void insertsSilenceAndFitsCue()throws Exception {
   File wav=File.createTempFile("speech", ".wav");try{try(FileOutputStream out=new FileOutputStream(wav)){WavDubExporter.writeHeader(out,8000,1,1600);for(int i=0;i<800;i++){out.write(0x34);out.write(0x12);}}
   ByteArrayOutputStream out=new ByteArrayOutputStream();WavDubExporter.export(Collections.singletonList(new WavDubExporter.Segment(100,200,wav)),out);byte[] b=out.toByteArray();assertEquals(44+3200,b.length);assertEquals(0,b[44]);assertEquals(0x34,b[44+1600]&255);assertEquals(0x12,b[44+1601]&255);
   }finally{wav.delete();}
 }
 @Test(expected=IOException.class) public void rejectsEmpty()throws Exception {WavDubExporter.export(Collections.emptyList(),new ByteArrayOutputStream());}
}
