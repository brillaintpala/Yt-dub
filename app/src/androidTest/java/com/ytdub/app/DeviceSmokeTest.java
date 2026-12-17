package com.ytdub.app;

import android.content.Context;
import android.net.Uri;
import androidx.core.content.FileProvider;
import androidx.test.core.app.ActivityScenario;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;

@RunWith(AndroidJUnit4.class)
public class DeviceSmokeTest {
    @Test public void launchActivity(){try(ActivityScenario<MainActivity> scenario=ActivityScenario.launch(MainActivity.class)){scenario.onActivity(activity->assertNotNull(activity.findViewById(android.R.id.content)));}}
    @Test public void contentUriStreamsRangesOnDevice() throws Exception {
        Context context=ApplicationProvider.getApplicationContext(); File dir=new File(context.getFilesDir(),"downloads");assertTrue(dir.isDirectory()||dir.mkdirs());File file=new File(dir,"smoke.mp4");
        try(FileOutputStream out=new FileOutputStream(file)){out.write("0123456789".getBytes(StandardCharsets.US_ASCII));}
        Uri uri=FileProvider.getUriForFile(context,context.getPackageName()+".files",file);
        try(LocalMediaServer server=new LocalMediaServer(new ContentMediaSource(context,uri))) {
            HttpURLConnection c=(HttpURLConnection)new URL(server.url()).openConnection();c.setRequestProperty("Range","bytes=2-5");assertEquals(206,c.getResponseCode());assertEquals("bytes 2-5/10",c.getHeaderField("Content-Range"));
            byte[] result=new byte[4];try(DataInputStream in=new DataInputStream(c.getInputStream())){in.readFully(result);}assertEquals("2345",new String(result,StandardCharsets.US_ASCII));c.disconnect();
        }finally{file.delete();}
    }
    @Test public void decodeAndPlayRealMediaOnDevice() throws Exception {
        Context context=ApplicationProvider.getApplicationContext();File dir=new File(context.getFilesDir(),"downloads");assertTrue(dir.isDirectory()||dir.mkdirs());File file=new File(dir,"synthetic.mp4");
        try(InputStream in=androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().getContext().getAssets().open("synthetic-video.mp4");FileOutputStream out=new FileOutputStream(file)){byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1)out.write(b,0,n);}
        Uri uri=FileProvider.getUriForFile(context,context.getPackageName()+".files",file);
        try {
            final long[] pcmBytes={0};VideoTranscriptionService.decode(context,uri,(position,duration)->{},(pcm,offset)->pcmBytes[0]+=pcm.length);assertTrue("Decoded PCM should contain audio",pcmBytes[0]>32000);
            try(LocalMediaServer server=new LocalMediaServer(new ContentMediaSource(context,uri))){android.media.MediaPlayer player=new android.media.MediaPlayer();try{player.setDataSource(server.url());player.prepare();assertTrue("Expected two-second video",player.getDuration()>=1500);player.start();player.seekTo(500);Thread.sleep(300);assertTrue(player.isPlaying());}finally{player.release();}}
        }finally{file.delete();}
    }
    @Test public void importsModelAndTranscribesSpeechOffline() throws Exception {
        Context context=ApplicationProvider.getApplicationContext();File dir=new File(context.getFilesDir(),"downloads");assertTrue(dir.isDirectory()||dir.mkdirs());File zip=new File(dir,"test-model.zip"),video=new File(dir,"real-speech.mp4");
        android.content.res.AssetManager assets=androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().getContext().getAssets();
        try {
            for(String name:new String[]{"test-model.zip","real-speech.mp4"}){File target=name.endsWith(".zip")?zip:video;try(InputStream in=assets.open(name);FileOutputStream out=new FileOutputStream(target)){byte[] b=new byte[32768];int n;while((n=in.read(b))!=-1)out.write(b,0,n);}}
            Uri modelUri=FileProvider.getUriForFile(context,context.getPackageName()+".files",zip);VoskModelManager.install(context,modelUri,"30f26242c4eb449f948e42cb302dd7a686cb29a3423a8367f99ff41780942498",message->{});
            String installedVersion=TranscriptionCache.voskVersion(context);
            try{VoskModelManager.install(context,modelUri,"0000000000000000000000000000000000000000000000000000000000000000",message->{});fail("A bad checksum must be rejected");}catch(IOException expected){assertTrue(expected.getMessage().contains("does not match"));}
            assertEquals("Failed import must preserve installed model",installedVersion,TranscriptionCache.voskVersion(context));
            Uri videoUri=FileProvider.getUriForFile(context,context.getPackageName()+".files",video);java.util.List<SubtitleService.Cue> cues=VideoTranscriptionService.transcribe(context,videoUri,(position,duration)->{});StringBuilder transcript=new StringBuilder();for(SubtitleService.Cue cue:cues)transcript.append(cue.text).append(' ');assertTrue("Expected recognized words, got: "+transcript,transcript.toString().contains("zero"));assertTrue("Expected timed cues",cues.get(0).end>cues.get(0).start);
        }finally{zip.delete();video.delete();VoskModelManager.delete(VoskModelManager.installed(context));}
    }
}
