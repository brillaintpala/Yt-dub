package com.ytdub.app;
import org.junit.Test;
import static org.junit.Assert.*;
public class NvidiaAsrServiceTest {
 @Test public void buildsMonoWav() throws Exception {byte[] result=NvidiaAsrService.wav(new byte[320]);assertEquals(364,result.length);assertEquals('R',result[0]);assertEquals('W',result[8]);assertEquals(0x80,result[24]&255);assertEquals(0x3e,result[25]&255);assertEquals(64,result[40]&255);assertEquals(1,result[41]&255);}
}
