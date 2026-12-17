package com.ytdub.app;

import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.net.Uri;
import java.io.*;
import java.nio.channels.FileChannel;

/** Grants the local server access only to this previously selected content URI. */
final class ContentMediaSource implements LocalMediaServer.Source {
    private final Context context;private final Uri uri;
    ContentMediaSource(Context context,Uri uri){this.context=context.getApplicationContext();this.uri=uri;}
    @Override public String mime(){return context.getContentResolver().getType(uri);}
    @Override public LocalMediaServer.Handle open() throws IOException {
        AssetFileDescriptor afd=context.getContentResolver().openAssetFileDescriptor(uri,"r");if(afd==null)throw new IOException("File is unavailable");
        try {FileInputStream input=afd.createInputStream();FileChannel channel=input.getChannel();long start=afd.getStartOffset(),length=afd.getLength();if(length<0)length=channel.size()-start;final long total=length;channel.position(start);
            return new LocalMediaServer.Handle(){public long length(){return total;}public void seek(long pos)throws IOException{channel.position(start+pos);}public int read(byte[] b,int off,int len)throws IOException{return input.read(b,off,len);}public void close()throws IOException{try{input.close();}finally{afd.close();}}};
        }catch(Exception e){afd.close();throw new IOException("This provider does not support seekable media",e);}
    }
}
