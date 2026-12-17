package com.ytdub.app;

import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.provider.OpenableColumns;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;

/** Cache only when the source exposes both size and modification time. */
final class TranscriptionCache {
    interface Job {List<SubtitleService.Cue> run()throws Exception;}
    static List<SubtitleService.Cue> get(Context c,Uri uri,String provider,Job job)throws Exception {
        File target=target(c,uri,provider);
        if(target!=null&&target.isFile()&&target.length()<=2*1024*1024){try(FileInputStream in=new FileInputStream(target);ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1)out.write(b,0,n);return SubtitleService.parse(out.toString("UTF-8"));}catch(Exception ignored){target.delete();}}
        List<SubtitleService.Cue> cues=job.run();
        if(target!=null){File temp=new File(target.getParentFile(),target.getName()+".tmp-"+System.nanoTime());try(FileOutputStream out=new FileOutputStream(temp)){out.write(SubtitleService.format(cues).getBytes(StandardCharsets.UTF_8));}catch(Exception ignored){temp.delete();return cues;}if(!temp.renameTo(target))temp.delete();}
        return cues;
    }
    private static File target(Context c,Uri uri,String provider){
        try{long size=-1,modified=-1;
            if((c.getPackageName()+".files").equals(uri.getAuthority())){String path=uri.getLastPathSegment();if(path!=null&&path.matches("[a-f0-9-]{36}\\.mp4")){File f=new File(DownloadWorker.directory(c),path);if(f.isFile()){size=f.length();modified=f.lastModified();}}}
            if(size<0||modified<=0){try(Cursor cursor=c.getContentResolver().query(uri,new String[]{OpenableColumns.SIZE,DocumentsContract.Document.COLUMN_LAST_MODIFIED},null,null,null)){if(cursor!=null&&cursor.moveToFirst()){int a=cursor.getColumnIndex(OpenableColumns.SIZE),b=cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED);if(a>=0&&!cursor.isNull(a))size=cursor.getLong(a);if(b>=0&&!cursor.isNull(b))modified=cursor.getLong(b);}}}
            if(size<0||modified<=0)return null;String value=uri+"\n"+size+"\n"+modified+"\n"+provider;byte[] hash=MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));StringBuilder name=new StringBuilder("asr-");for(byte b:hash)name.append(String.format(Locale.ROOT,"%02x",b&255));return new File(c.getCacheDir(),name+".srt");
        }catch(Exception e){return null;}
    }
    static String voskVersion(Context c){File root=VoskModelManager.installed(c), marker=new File(root,".ytdub-model-id");try(FileInputStream in=new FileInputStream(marker)){byte[] bytes=new byte[64];int n=in.read(bytes);String id=new String(bytes,0,n,StandardCharsets.UTF_8);if(id.matches("[a-f0-9-]{36}"))return "vosk-0.3.47:"+id;}catch(Exception ignored){}File model=new File(root,"am/final.mdl");return "vosk-legacy-0.3.47:"+model.length()+":"+model.lastModified();}
}
