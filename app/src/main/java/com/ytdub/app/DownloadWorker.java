package com.ytdub.app;

import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.os.Build;
import androidx.annotation.NonNull;
import androidx.core.app.NotificationCompat;
import androidx.work.*;
import java.io.*;
import java.net.*;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

/** An explicitly requested, authorized direct-file transfer. No media-site extraction. */
public final class DownloadWorker extends Worker {
    private static final Object LOCK=new Object();
    static final String WORK="authorized-download", PREF="authorized-transfer";
    public DownloadWorker(@NonNull Context c,@NonNull WorkerParameters p){super(c,p);}
    static File directory(Context c){File f=new File(c.getFilesDir(),"downloads");f.mkdirs();return f;}
    static File partial(Context c,String id){return new File(directory(c),id+".part");}
    static File completed(Context c,String id){return new File(directory(c),id+".mp4");}
    static URL checkedUrl(String value)throws IOException {
        URL u=new URL(value);String host=u.getHost().toLowerCase(Locale.ROOT);
        if(!u.getProtocol().equalsIgnoreCase("https")||host.isEmpty()||u.getUserInfo()!=null||u.getPort()!=-1||host.equals("localhost")||host.endsWith(".localhost")||host.equals("youtu.be")||host.endsWith(".youtu.be")||host.equals("youtube.com")||host.endsWith(".youtube.com")||host.equals("googlevideo.com")||host.endsWith(".googlevideo.com")||host.matches("[0-9.]+")||host.contains(":"))throw new IOException("Use an authorized public HTTPS direct-file URL, not a YouTube URL.");
        for(InetAddress a:InetAddress.getAllByName(host)) if(a.isAnyLocalAddress()||a.isLoopbackAddress()||a.isSiteLocalAddress()||a.isLinkLocalAddress()||a.isMulticastAddress()||(a.getAddress().length==16&&(a.getAddress()[0]&0xfe)==0xfc))throw new IOException("Local and private network destinations are not supported.");
        return u;
    }
    private ForegroundInfo foreground(){
        NotificationManager nm=(NotificationManager)getApplicationContext().getSystemService(Context.NOTIFICATION_SERVICE);
        nm.createNotificationChannel(new NotificationChannel("transfers","Video downloads",NotificationManager.IMPORTANCE_LOW));
        Notification n=new NotificationCompat.Builder(getApplicationContext(),"transfers").setSmallIcon(android.R.drawable.stat_sys_download).setContentTitle("Downloading authorized video").setContentText("Open Dub Studio to view progress or pause.").setOngoing(true).build();
        if(Build.VERSION.SDK_INT>=29)return new ForegroundInfo(417,n,ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
        return new ForegroundInfo(417,n);
    }
    @NonNull @Override public Result doWork() {
        synchronized(LOCK){
            Context c=getApplicationContext();android.content.SharedPreferences p=c.getSharedPreferences(PREF,Context.MODE_PRIVATE);String id=getInputData().getString("id"),url=getInputData().getString("url");
            if(id==null||!id.matches("[a-f0-9-]{36}")||url==null)return Result.failure();
            try {
                if(isStopped()||!id.equals(p.getString("id",""))||!"running".equals(p.getString("state","")))return Result.success();
                setForegroundAsync(foreground()).get();File part=partial(c,id),dest=completed(c,id);long existing=part.exists()?part.length():0;String etag=p.getString("etag","");String modified=p.getString("modified","");
                if(existing>0&&etag.isEmpty()&&modified.isEmpty()){if(!part.delete())throw new IOException("Cannot restart partial download");existing=0;}
                HttpURLConnection conn=null;URL current=checkedUrl(url);
                try {
                    for(int redirects=0;;redirects++) {
                        conn=(HttpURLConnection)current.openConnection();conn.setInstanceFollowRedirects(false);conn.setConnectTimeout(15000);conn.setReadTimeout(20000);conn.setRequestProperty("Accept-Encoding","identity");
                        if(existing>0){conn.setRequestProperty("Range","bytes="+existing+"-");conn.setRequestProperty("If-Range",!etag.isEmpty()?etag:modified);}
                        int status=conn.getResponseCode();if(status>=300&&status<400){String location=conn.getHeaderField("Location");conn.disconnect();if(location==null||redirects>=5)throw new IOException("Too many or invalid redirects");current=checkedUrl(new URL(current,location).toString());continue;}break;
                    }
                    int code=conn.getResponseCode();if(code==429||code==500||code==502||code==503||code==504)throw new Retryable("Server returned HTTP "+code);
                    if(code!=200&&code!=206)throw new IOException("Server returned HTTP "+code);
                    String contentRange=conn.getHeaderField("Content-Range");long rangeTotal=-1;if(code==206){if(existing==0)throw new IOException("Unexpected partial response");rangeTotal=DownloadRange.validate(contentRange,existing,conn.getContentLengthLong());}
                    if(code==206){String receivedTag=conn.getHeaderField("ETag"),receivedModified=conn.getHeaderField("Last-Modified");if(!etag.isEmpty() && !etag.equals(receivedTag))throw new IOException("The remote file changed; start a new download.");if(etag.isEmpty()&&!modified.isEmpty()&&!modified.equals(receivedModified))throw new IOException("The remote file changed; start a new download.");}
                    if(code==200)existing=0;
                    String type=conn.getContentType();if(type!=null&&(type.toLowerCase(Locale.ROOT).startsWith("text/")||type.toLowerCase(Locale.ROOT).contains("html")))throw new IOException("URL returned text rather than a video file.");
                    String newTag=conn.getHeaderField("ETag"),newModified=conn.getHeaderField("Last-Modified"); if(newTag==null||newTag.startsWith("W/"))newTag="";if(newModified==null)newModified="";
                    long length=conn.getContentLengthLong(),total=DownloadRange.expectedTotal(code,existing,length,rangeTotal);long done=existing;
                    p.edit().putString("etag",newTag).putString("modified",newModified).putLong("total",total).putLong("done",done).apply();
                    try(InputStream in=conn.getInputStream();FileOutputStream out=new FileOutputStream(part,existing>0)) {
                        byte[] buffer=new byte[65536];long last=0;int count;
                        while(!isStopped()&&(count=in.read(buffer))!=-1){if(isStopped()||!id.equals(p.getString("id","")))return Result.success();out.write(buffer,0,count);done+=count;long now=android.os.SystemClock.elapsedRealtime();if(now-last>=500){p.edit().putLong("done",done).apply();last=now;}}
                        out.flush();if(isStopped())return Result.success();
                    }
                    if(isStopped()||!id.equals(p.getString("id","")))return Result.success();if(total>=0&&done!=total)throw new Retryable("Transfer interrupted");
                    if(!part.renameTo(dest))throw new IOException("Cannot save completed video");
                    p.edit().putLong("done",done).putLong("total",done).putString("state","complete").remove("error").apply();return Result.success();
                } finally {if(conn!=null)conn.disconnect();}
            } catch(Exception e) {
                // A replaced or paused transfer must never overwrite the new transfer's state.
                if(isStopped()||!ownsTransfer(id,p.getString("id",""),p.getString("state","")))return Result.success();
                if(e instanceof Retryable||e instanceof SocketTimeoutException||e instanceof UnknownHostException){p.edit().putString("error","Temporary network error; Android will retry.").apply();return Result.retry();}
                p.edit().putString("state","failed").putString("error",e.getMessage()==null?"Download failed":e.getMessage()).apply();return Result.failure();
            }
        }
    }
    static boolean ownsTransfer(String workerId,String currentId,String state){return workerId!=null&&workerId.equals(currentId)&&"running".equals(state);}
    static void enqueue(Context context,String id,String url){
        Data data=new Data.Builder().putString("id",id).putString("url",url).build();
        OneTimeWorkRequest request=new OneTimeWorkRequest.Builder(DownloadWorker.class).setInputData(data).setConstraints(new Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).setBackoffCriteria(BackoffPolicy.EXPONENTIAL,10,TimeUnit.SECONDS).build();
        WorkManager.getInstance(context).enqueueUniqueWork(WORK,ExistingWorkPolicy.REPLACE,request);
    }
    private static final class Retryable extends IOException {Retryable(String message){super(message);}}
}
