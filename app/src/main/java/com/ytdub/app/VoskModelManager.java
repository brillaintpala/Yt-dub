package com.ytdub.app;

import android.content.Context;
import android.net.Uri;
import java.io.*;
import java.util.zip.*;

/** Imports a user-selected model archive without allowing archive paths to escape storage. */
final class VoskModelManager {
    interface Progress { void update(String message); }
    private static final long LIMIT=2L*1024*1024*1024;
    static File installed(Context c){return new File(c.getFilesDir(),"vosk-model");}
    static void delete(File root) {if(root.isDirectory()){File[] files=root.listFiles(); if(files!=null)for(File f:files)delete(f);} root.delete();}
    static long size(File root) {if(root.isFile())return root.length();long sum=0; File[] files=root.listFiles();if(files!=null)for(File f:files)sum+=size(f);return sum;}
    static void install(Context c, Uri uri, String expectedHash, Progress progress) throws Exception {
        String expected=expectedHash==null?"":expectedHash.trim().toLowerCase(java.util.Locale.ROOT);
        if(!expected.isEmpty()&&!expected.matches("[0-9a-f]{64}"))throw new IOException("SHA-256 must be 64 hexadecimal characters");
        File temp=new File(c.getFilesDir(),"vosk-import-"+System.nanoTime()); if(!temp.mkdir())throw new IOException("Cannot create model directory");
        // Snapshot the selected stream once: a mutable document provider must not be
        // able to supply different bytes for verification and extraction.
        File archive=new File(temp,"archive.zip");
        try {
            progress.update("Copying and verifying speech model archive…");
            try(InputStream in=c.getContentResolver().openInputStream(uri);OutputStream out=new BufferedOutputStream(new FileOutputStream(archive))){
                if(in==null)throw new IOException("Cannot read model archive");
                String actual=copyAndHash(in,out);
                if(!expected.isEmpty()&&!expected.equals(actual))throw new IOException("Model archive SHA-256 does not match");
            }
            File extracted=new File(temp,"extracted");if(!extracted.mkdir())throw new IOException("Cannot create extraction directory");
            String base=extracted.getCanonicalPath()+File.separator; long total=0;int entries=0;
            try(InputStream raw=new FileInputStream(archive)) {
                if(raw==null)throw new IOException("Cannot open model archive");
                try(ZipInputStream zip=new ZipInputStream(new BufferedInputStream(raw))) {
                    ZipEntry entry;
                    while((entry=zip.getNextEntry())!=null) {
                        if(Thread.currentThread().isInterrupted())throw new InterruptedIOException("Import interrupted");
                        if(++entries>10000)throw new IOException("Too many archive entries");
                        File out=new File(extracted,entry.getName()); if(!out.getCanonicalPath().startsWith(base))throw new IOException("Unsafe archive path");
                        if(entry.isDirectory()){if(!out.isDirectory()&&!out.mkdirs())throw new IOException("Cannot create model directory");continue;}
                        File parent=out.getParentFile(); if(!parent.isDirectory()&&!parent.mkdirs())throw new IOException("Cannot create model directory");
                        try(OutputStream dest=new BufferedOutputStream(new FileOutputStream(out))) {byte[] b=new byte[32768];int n;long last=0;while((n=zip.read(b))!=-1){if(Thread.currentThread().isInterrupted())throw new InterruptedIOException("Import interrupted");total+=n;if(total>LIMIT)throw new IOException("Model exceeds 2 GB limit");dest.write(b,0,n);long now=android.os.SystemClock.elapsedRealtime();if(now-last>=500){last=now;progress.update(String.format(java.util.Locale.ROOT,"Importing speech model: %.1f MB extracted",total/1048576.0));}}}
                        progress.update(String.format(java.util.Locale.ROOT,"Importing speech model: %.1f MB",total/1048576.0));
                    }
                }
            }
            File root=find(extracted,0); if(root==null)throw new IOException("Not a supported Vosk model archive (missing am/final.mdl or conf/model.conf)");
            // Validate with Vosk itself before replacing the previous model.
            try(org.vosk.Model ignored=new org.vosk.Model(root.getAbsolutePath())) {}
            try(FileOutputStream marker=new FileOutputStream(new File(root,".ytdub-model-id"))){marker.write(java.util.UUID.randomUUID().toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));}
            File target=installed(c), backup=new File(c.getFilesDir(),"vosk-previous"); delete(backup);
            if(target.exists()&&!target.renameTo(backup))throw new IOException("Cannot replace existing model");
            if(!root.renameTo(target)){if(backup.exists())backup.renameTo(target);throw new IOException("Cannot save imported model");}
            delete(backup);
        } finally {delete(temp);}
    }
    static String copyAndHash(InputStream in,OutputStream out)throws Exception {
        java.security.MessageDigest digest=java.security.MessageDigest.getInstance("SHA-256");byte[] b=new byte[32768];int n;long total=0;
        while((n=in.read(b))!=-1){if(Thread.currentThread().isInterrupted())throw new InterruptedIOException("Import interrupted");total+=n;if(total>LIMIT)throw new IOException("Archive exceeds 2 GB limit");digest.update(b,0,n);out.write(b,0,n);}
        StringBuilder result=new StringBuilder();for(byte value:digest.digest())result.append(String.format(java.util.Locale.ROOT,"%02x",value&255));return result.toString();
    }
    static String sha256(InputStream in)throws Exception {java.security.MessageDigest digest=java.security.MessageDigest.getInstance("SHA-256");byte[] b=new byte[32768];int n;long total=0;while((n=in.read(b))!=-1){if(Thread.currentThread().isInterrupted())throw new InterruptedIOException("Verification interrupted");total+=n;if(total>LIMIT)throw new IOException("Archive exceeds 2 GB limit");digest.update(b,0,n);}StringBuilder out=new StringBuilder();for(byte value:digest.digest())out.append(String.format(java.util.Locale.ROOT,"%02x",value&255));return out.toString();}
    private static File find(File root,int depth){if(new File(root,"am/final.mdl").isFile()&&new File(root,"conf/model.conf").isFile())return root;if(depth>=3)return null;File[] children=root.listFiles();if(children!=null)for(File child:children)if(child.isDirectory()){File found=find(child,depth+1);if(found!=null)return found;}return null;}
}
