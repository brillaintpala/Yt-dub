package com.ytdub.app;

import android.media.MediaPlayer;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.File;

/** Keeps at most one cue player alive; cue audio cannot overlap the next cue. */
final class TimedDubPlayer {
    private final File dir;
    private final JSONArray cues;
    private MediaPlayer player;
    private int active=-1;
    TimedDubPlayer(File dir, String manifest) throws Exception { this.dir=dir; cues=new JSONArray(manifest); }
    void sync(long videoMs, boolean playing, float videoSpeed) throws Exception {
        int index=-1;
        if(playing) for(int i=0;i<cues.length();i++) {JSONObject c=cues.getJSONObject(i); if(videoMs>=c.getLong("start") && videoMs<c.getLong("end")){index=i;break;} }
        if(index!=active) {
            releasePlayer(); active=index;
            if(index>=0) { player=new MediaPlayer(); player.setDataSource(new File(dir,index+".wav").getAbsolutePath()); player.prepare(); }
        }
        if(player==null)return;
        JSONObject c=cues.getJSONObject(index);
        long slot=c.getLong("end")-c.getLong("start");
        float fit=Math.max(1f,Math.min(2f, player.getDuration()/(float)slot));
        int expected=(int)Math.min(player.getDuration(),Math.max(0,(videoMs-c.getLong("start"))*fit));
        if(expected>=player.getDuration()){ if(player.isPlaying())player.pause(); return; }
        if(Math.abs(player.getCurrentPosition()-expected)>250)player.seekTo(expected);
        if(!player.isPlaying()) player.start();
        try {player.setPlaybackParams(player.getPlaybackParams().setSpeed(Math.min(4f,videoSpeed*fit)));} catch(Exception ignored) {}
    }
    private void releasePlayer(){if(player!=null){player.release();player=null;}}
    void release(){releasePlayer(); active=-1;}
}
