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
}
