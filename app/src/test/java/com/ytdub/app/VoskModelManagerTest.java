package com.ytdub.app;
import org.junit.Test;
import static org.junit.Assert.*;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
public class VoskModelManagerTest {
 @Test public void computesSha256()throws Exception {assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",VoskModelManager.sha256(new ByteArrayInputStream("abc".getBytes(StandardCharsets.UTF_8))));}
 @Test public void copiedBytesAreTheBytesHashed() throws Exception {byte[] source="abc".getBytes(StandardCharsets.UTF_8);java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream();assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",VoskModelManager.copyAndHash(new ByteArrayInputStream(source),out));assertArrayEquals(source,out.toByteArray());}
}
