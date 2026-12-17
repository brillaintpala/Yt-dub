package com.ytdub.app;

import android.app.*;
import android.content.*;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.*;
import android.provider.OpenableColumns;
import android.speech.tts.TextToSpeech;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.util.Locale;

/** Native, dependency-free preview. Media is read through Android content providers. */
public class MainActivity extends Activity implements TextToSpeech.OnInitListener {
    private static final int PICK_VIDEO = 10;
    private static final int BG=0xff0c1016, PANEL=0xff171e27, LINE=0xff27313d, TEXT=0xffedf3f5, MUTED=0xff93a3ae, ACCENT=0xffb8f36b;
    private android.content.SharedPreferences prefs;
    private LinearLayout root, body, nav;
    private VideoView video;
    private Uri current;
    private TextToSpeech tts;
    private boolean ttsReady;
    private String page="Home";
    private final Handler handler = new Handler(Looper.getMainLooper());
    private long downloadId = -1;
    private boolean prepared;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        prefs=getSharedPreferences("studio", MODE_PRIVATE);
        downloadId=prefs.getLong("download_id",-1);
        tts=new TextToSpeech(this,this);
        show("Home");
    }
    @Override public void onInit(int status) { ttsReady=status==TextToSpeech.SUCCESS; }
    private int dp(float n) { return (int)(getResources().getDisplayMetrics().density*n+.5f); }
    private GradientDrawable shape(int color, int stroke, int radius) { GradientDrawable d=new GradientDrawable(); d.setColor(color); d.setCornerRadius(dp(radius)); if(stroke!=0)d.setStroke(dp(1),stroke); return d; }
    private TextView text(String s,int size,int color) { TextView t=new TextView(this); t.setText(s); t.setTextSize(size); t.setTextColor(color); return t; }
    private LinearLayout column() { LinearLayout l=new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL); return l; }
    private void gap(LinearLayout l,int h) { View v=new View(this); l.addView(v,new LinearLayout.LayoutParams(1,dp(h))); }
    private void label(LinearLayout l,String s,int size,int color) { TextView t=text(s,size,color); l.addView(t); }
    private TextView heading(String s) { TextView t=text(s,26,TEXT); t.setTypeface(null,Typeface.BOLD); return t; }
    private LinearLayout card(LinearLayout parent) { LinearLayout c=column(); c.setPadding(dp(18),dp(18),dp(18),dp(18)); c.setBackground(shape(PANEL,LINE,14)); parent.addView(c,new LinearLayout.LayoutParams(-1,-2)); return c; }
    private Button button(String s, boolean primary, Runnable action) { Button b=new Button(this); b.setText(s); b.setTextSize(13); b.setAllCaps(false); b.setTextColor(primary?BG:TEXT); b.setTypeface(null,Typeface.BOLD); b.setBackground(shape(primary?ACCENT:0xff252f3a,0,9)); b.setPadding(dp(12),0,dp(12),0); b.setOnClickListener(v->action.run()); return b; }
    private void addButton(LinearLayout parent,String s,boolean primary,Runnable action) { Button b=button(s,primary,action); LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,dp(48)); p.topMargin=dp(10); parent.addView(b,p); }
    private EditText input(String hint) { EditText e=new EditText(this); e.setSingleLine(true); e.setTextColor(TEXT); e.setHintTextColor(MUTED); e.setTextSize(14); e.setHint(hint); e.setPadding(dp(14),dp(10),dp(14),dp(10)); e.setBackground(shape(BG,LINE,8)); return e; }
    private void toast(String s) { Toast.makeText(this,s,Toast.LENGTH_LONG).show(); }
    private void title(String eyebrow,String title,String description) { label(body,eyebrow.toUpperCase(Locale.ROOT),11,ACCENT); gap(body,8); body.addView(heading(title)); gap(body,7); label(body,description,14,MUTED); gap(body,22); }
    private void show(String dest) {
        savePosition(); if(video!=null) { video.stopPlayback(); video=null; } prepared=false;
        page=dest; root=column(); root.setBackgroundColor(BG); setContentView(root);
        LinearLayout top=new LinearLayout(this); top.setGravity(Gravity.CENTER_VERTICAL); top.setPadding(dp(20),dp(18),dp(20),dp(14));
        TextView brand=text("◉  DUB STUDIO",16,TEXT); brand.setTypeface(null,Typeface.BOLD); top.addView(brand,new LinearLayout.LayoutParams(0,-2,1)); TextView badge=text("ANDROID  /  PREVIEW",10,ACCENT); top.addView(badge); root.addView(top);
        HorizontalScrollView scrollNav=new HorizontalScrollView(this); scrollNav.setHorizontalScrollBarEnabled(false); nav=new LinearLayout(this); nav.setPadding(dp(12),0,dp(12),dp(8)); scrollNav.addView(nav); root.addView(scrollNav);
        for(String n:new String[]{"Home","Dub Video","Downloads","Library","Offline Models","Settings"}) { TextView tab=text(n,13,n.equals(dest)?ACCENT:MUTED); tab.setPadding(dp(12),dp(10),dp(12),dp(10)); tab.setOnClickListener(v->show(n)); nav.addView(tab); }
        View divider=new View(this); divider.setBackgroundColor(LINE); root.addView(divider,new LinearLayout.LayoutParams(-1,dp(1)));
        ScrollView scroll=new ScrollView(this); scroll.setFillViewport(true); body=column(); body.setPadding(dp(20),dp(24),dp(20),dp(40)); scroll.addView(body); root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        switch(dest) { case "Dub Video": player(); break; case "Downloads": downloads(); break; case "Library": library(); break; case "Offline Models": models(); break; case "Settings": settings(); break; default: home(); }
    }
    private void pick() { Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT); i.addCategory(Intent.CATEGORY_OPENABLE); i.setType("video/*"); i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION); startActivityForResult(i,PICK_VIDEO); }
    @Override protected void onActivityResult(int request,int result,Intent data) { super.onActivityResult(request,result,data); if(request==PICK_VIDEO && result==RESULT_OK && data!=null && data.getData()!=null) { Uri u=data.getData(); try { getContentResolver().takePersistableUriPermission(u,Intent.FLAG_GRANT_READ_URI_PERMISSION); } catch(SecurityException e) { toast("This provider did not grant persistent access."); } open(u,displayName(u)); } }
    private String displayName(Uri u) { try(Cursor c=getContentResolver().query(u,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)) { if(c!=null&&c.moveToFirst()) return c.getString(0); } catch(Exception ignored) {} return "Video"; }
    private JSONArray entries() { try { return new JSONArray(prefs.getString("library","[]")); } catch(Exception e) { return new JSONArray(); } }
    private void open(Uri uri,String name) { current=uri; JSONArray old=entries(), next=new JSONArray(); try { JSONObject o=new JSONObject(); o.put("uri",uri.toString()); o.put("name",name); next.put(o); for(int i=0;i<old.length();i++) if(!uri.toString().equals(old.getJSONObject(i).optString("uri"))) next.put(old.getJSONObject(i)); } catch(JSONException ignored) {} prefs.edit().putString("library",next.toString()).putString("current",uri.toString()).apply(); show("Dub Video"); }
    private void home() {
        title("Your creative workspace","Make every story travel.","A quieter place to watch, write and prepare your next dub.");
        LinearLayout c=card(body); label(c,"START WITH A VIDEO",11,ACCENT); gap(c,10); label(c,"Bring your own media",21,TEXT); gap(c,7); label(c,"Open a local video for offline playback, or visit a YouTube link in its official player.",14,MUTED);
        addButton(c,"Open a video file  ↗",true,this::pick); gap(c,15); EditText url=input("Paste a YouTube URL"); c.addView(url,new LinearLayout.LayoutParams(-1,dp(48))); addButton(c,"Open on YouTube",false,()->openYoutube(url.getText().toString().trim()));
        gap(body,22); LinearLayout info=card(body); label(info,"✦  PREVIEW BUILD",11,ACCENT); gap(info,9); label(info,"Dubbing is still in development",17,TEXT); gap(info,6); label(info,"Use the player and transcript notes today. AI transcription, translation and synchronized dubbing are not yet available.",14,MUTED); addButton(info,"Explore your library  →",false,()->show("Library"));
    }
    private void openYoutube(String value) { try { Uri u=Uri.parse(value); String host=u.getHost(); if(!"https".equalsIgnoreCase(u.getScheme())||host==null||!(host.equalsIgnoreCase("youtube.com")||host.equalsIgnoreCase("www.youtube.com")||host.equalsIgnoreCase("m.youtube.com")||host.equalsIgnoreCase("youtu.be"))) { toast("Enter a valid HTTPS YouTube URL."); return; } startActivity(new Intent(Intent.ACTION_VIEW,u)); } catch(Exception e) { toast("No app available to open this link."); } }
    private void player() {
        title("Studio / Player","Your dubbing workspace","Play your media and work with transcript notes.");
        if(current==null) { String saved=prefs.getString("current",null); if(saved!=null) current=Uri.parse(saved); }
        if(current==null) { LinearLayout c=card(body); label(c,"No video selected",18,TEXT); label(c,"Choose a video to start watching.",14,MUTED); addButton(c,"Open a video file",true,this::pick); return; }
        LinearLayout c=card(body); label(c,displayName(current),16,TEXT); gap(c,12);
        video=new VideoView(this); video.setBackgroundColor(Color.BLACK); c.addView(video,new LinearLayout.LayoutParams(-1,dp(210))); MediaController mc=new MediaController(this); mc.setAnchorView(video); video.setMediaController(mc);
        Uri playing=current; video.setOnPreparedListener(mp->{ prepared=true; video.setBackgroundColor(Color.TRANSPARENT); int pos=prefs.getInt("pos:"+playing,0); if(pos>0) video.seekTo(pos); mp.setVolume(prefs.getBoolean("audio",true)?1:0,prefs.getBoolean("audio",true)?1:0); try { mp.setPlaybackParams(mp.getPlaybackParams().setSpeed(prefs.getFloat("speed",1f))); } catch(Exception ignored) {} });
        video.setOnErrorListener((mp,what,extra)->{ prepared=false; toast("Unable to play this video. Check file access and format."); return true; }); video.setVideoURI(current);
        addButton(c,"Play / pause",true,()->{ if(video!=null) { if(video.isPlaying()) video.pause(); else video.start(); } });
        LinearLayout row=new LinearLayout(this); c.addView(row); Button back=button("−10 sec",false,()->seek(-10000)); Button forward=button("+10 sec",false,()->seek(10000)); LinearLayout.LayoutParams rp=new LinearLayout.LayoutParams(0,dp(44),1); rp.setMargins(0,dp(8),dp(5),0); row.addView(back,rp); LinearLayout.LayoutParams rp2=new LinearLayout.LayoutParams(0,dp(44),1); rp2.setMargins(dp(5),dp(8),0,0); row.addView(forward,rp2);
        gap(c,12); label(c,"Use the player controls to seek. Playback position is saved on leaving.",12,MUTED); addButton(c,"Choose another video",false,this::pick);
        gap(body,20); LinearLayout notes=card(body); label(notes,"TRANSCRIPT NOTES",11,ACCENT); gap(notes,8); label(notes,"Original & translation",19,TEXT); gap(notes,6); label(notes,"Edit manually. Text-to-speech reads the translation independently; it does not create a synchronized track.",13,MUTED); gap(notes,12);
        EditText original=input("Original transcript"); original.setSingleLine(false); original.setMinLines(3); notes.addView(original,new LinearLayout.LayoutParams(-1,-2)); gap(notes,10); EditText translated=input("Translated transcript"); translated.setSingleLine(false); translated.setMinLines(3); notes.addView(translated,new LinearLayout.LayoutParams(-1,-2)); String key=current.toString(); original.setText(prefs.getString("original:"+key,"")); translated.setText(prefs.getString("translated:"+key,""));
        addButton(notes,"Save notes",false,()->{ prefs.edit().putString("original:"+key,original.getText().toString()).putString("translated:"+key,translated.getText().toString()).apply(); toast("Notes saved on this device."); });
        addButton(notes,"Read translated text",false,()->{ if(!ttsReady) { toast("Text-to-speech is not ready. Install a voice in Android settings."); return; } String lang=prefs.getString("language","en"); int result=tts.setLanguage(Locale.forLanguageTag(lang)); if(result==TextToSpeech.LANG_MISSING_DATA||result==TextToSpeech.LANG_NOT_SUPPORTED) { toast("Install a compatible voice in Android text-to-speech settings."); return; } String content=translated.getText().toString().trim(); if(content.isEmpty()) { toast("Add translated text first."); return; } tts.speak(content,TextToSpeech.QUEUE_FLUSH,null,"translation"); }); addButton(notes,"Stop reading",false,()->tts.stop());
    }
    private void seek(int delta) { if(video!=null&&prepared) video.seekTo(Math.max(0,Math.min(video.getDuration(),video.getCurrentPosition()+delta))); }
    private void savePosition() { if(video!=null&&current!=null&&prepared) { try { prefs.edit().putInt("pos:"+current,video.getCurrentPosition()).apply(); } catch(Exception ignored) {} } }
    private void library() { title("Collection","Media library","Your recently opened files, all in one place."); JSONArray a=entries(); if(a.length()==0) { LinearLayout c=card(body); label(c,"Your library is empty",18,TEXT); label(c,"Open a video to add it here.",14,MUTED); addButton(c,"Open video",true,this::pick); return; } for(int i=0;i<a.length();i++) { JSONObject o=a.optJSONObject(i); if(o==null)continue; String u=o.optString("uri"), name=o.optString("name","Video"); LinearLayout c=card(body); label(c,"▣  " + name,16,TEXT); gap(c,5); label(c,"Stored by your file provider · access may change",12,MUTED); addButton(c,"Open",true,()->open(Uri.parse(u),name)); addButton(c,"Remove from library",false,()->{ JSONArray old=entries(), next=new JSONArray(); for(int j=0;j<old.length();j++) { JSONObject item=old.optJSONObject(j); if(item!=null&&!u.equals(item.optString("uri"))) next.put(item); } prefs.edit().putString("library",next.toString()).apply(); if(current!=null&&u.equals(current.toString())) {current=null; prefs.edit().remove("current").apply();} show("Library"); }); gap(body,12); } }
    private void downloads() {
        title("Transfers","Downloads","Save authorized direct video files using Android Download Manager.");
        LinearLayout c=card(body); label(c,"NEW DOWNLOAD",11,ACCENT); gap(c,8); label(c,"Direct HTTPS video URL",18,TEXT); gap(c,8); label(c,"Only download files you have permission to save. YouTube links are not supported here.",13,MUTED); gap(c,12); EditText url=input("https://example.com/video.mp4"); c.addView(url,new LinearLayout.LayoutParams(-1,dp(48)));
        addButton(c,"Start download",true,()->{ try { Uri u=Uri.parse(url.getText().toString().trim()); String host=u.getHost(); if(!"https".equalsIgnoreCase(u.getScheme())||host==null||host.isEmpty()||host.equalsIgnoreCase("youtu.be")||host.toLowerCase(Locale.ROOT).equals("youtube.com")||host.toLowerCase(Locale.ROOT).endsWith(".youtube.com")||host.toLowerCase(Locale.ROOT).endsWith(".googlevideo.com")) { toast("Use an authorized direct HTTPS URL, not a YouTube link."); return; } DownloadManager dm=(DownloadManager)getSystemService(DOWNLOAD_SERVICE); DownloadManager.Request req=new DownloadManager.Request(u); req.setTitle("Dub Studio video"); req.setDescription("Authorized video download"); req.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED); req.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS,"dub-studio-"+System.currentTimeMillis()+".mp4"); downloadId=dm.enqueue(req); prefs.edit().putLong("download_id",downloadId).apply(); toast("Download started. Android manages the transfer."); show("Downloads"); } catch(Exception e) { toast("Could not start download: "+e.getMessage()); } });
        gap(body,18); LinearLayout status=card(body); label(status,"LATEST TRANSFER",11,ACCENT); gap(status,8);
        if(downloadId<0) { label(status,"No downloads yet",16,TEXT); return; }
        DownloadManager dm=(DownloadManager)getSystemService(DOWNLOAD_SERVICE);
        try(Cursor cursor=dm.query(new DownloadManager.Query().setFilterById(downloadId))) { if(cursor==null||!cursor.moveToFirst()) { label(status,"Download not found in Android Download Manager.",14,MUTED); return; } int state=cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS)); long done=cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)); long total=cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)); String stateText=state==DownloadManager.STATUS_SUCCESSFUL?"Completed":state==DownloadManager.STATUS_FAILED?"Failed":state==DownloadManager.STATUS_PAUSED?"Paused by Android":state==DownloadManager.STATUS_RUNNING?"Downloading":"Pending"; label(status,stateText,18,TEXT); gap(status,5); label(status,String.format(Locale.ROOT,"%.1f MB%s",done/1048576.0,total>0?String.format(Locale.ROOT," / %.1f MB",total/1048576.0):" / size unknown"),13,MUTED); if(state==DownloadManager.STATUS_FAILED) label(status,"System reason code: "+cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON)),12,MUTED); if(state==DownloadManager.STATUS_SUCCESSFUL) addButton(status,"Open downloaded video",true,()->{ Uri uri=dm.getUriForDownloadedFile(downloadId); if(uri==null) toast("The downloaded file is unavailable."); else open(uri,"Downloaded video"); }); if(state!=DownloadManager.STATUS_SUCCESSFUL) addButton(status,"Cancel transfer",false,()->{ dm.remove(downloadId); downloadId=-1; prefs.edit().remove("download_id").apply(); show("Downloads"); }); addButton(status,"Refresh status",false,()->show("Downloads")); } catch(Exception e) { label(status,"Unable to read download status.",14,MUTED); }
    }
    private void models() { title("On-device AI","Offline models","Private processing, on your terms."); LinearLayout c=card(body); label(c,"NOT AVAILABLE YET",11,ACCENT); gap(c,10); label(c,"Offline dubbing is in development",19,TEXT); gap(c,8); label(c,"Whisper, translation models and Piper are not bundled or configured in this preview. No model downloads or inference are simulated. Local video playback remains available offline.",14,MUTED); }
    private void settings() {
        title("Preferences","Make it yours","Playback and text-to-speech preferences are saved on this device.");
        LinearLayout c=card(body); label(c,"PLAYBACK",11,ACCENT); gap(c,8); Switch audio=new Switch(this); audio.setText("Original audio"); audio.setTextColor(TEXT); audio.setChecked(prefs.getBoolean("audio",true)); audio.setOnCheckedChangeListener((b,checked)->prefs.edit().putBoolean("audio",checked).apply()); c.addView(audio); gap(c,14); label(c,"Playback speed",14,TEXT); Spinner speed=new Spinner(this); String[] speeds={"0.75×","1.0×","1.25×","1.5×","2.0×"}; float[] values={.75f,1f,1.25f,1.5f,2f}; ArrayAdapter<String> sa=new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,speeds); speed.setAdapter(sa); int selected=1; for(int i=0;i<values.length;i++)if(values[i]==prefs.getFloat("speed",1f))selected=i; speed.setSelection(selected); speed.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){ public void onItemSelected(android.widget.AdapterView<?> p,View v,int pos,long id){prefs.edit().putFloat("speed",values[pos]).apply();} public void onNothingSelected(android.widget.AdapterView<?> p){} }); c.addView(speed); gap(c,8); label(c,"Changes apply the next time a video is opened.",12,MUTED);
        gap(body,16); LinearLayout voice=card(body); label(voice,"TEXT-TO-SPEECH",11,ACCENT); gap(voice,8); label(voice,"Language tag",15,TEXT); gap(voice,7); label(voice,"For example en, hi, ml or es. Voice data must be installed in Android settings.",13,MUTED); gap(voice,9); EditText lang=input("en"); lang.setText(prefs.getString("language","en")); voice.addView(lang,new LinearLayout.LayoutParams(-1,dp(48))); addButton(voice,"Save language",false,()->{ String value=lang.getText().toString().trim(); if(value.isEmpty()||Locale.forLanguageTag(value).getLanguage().isEmpty()) { toast("Enter a valid language tag."); return; } prefs.edit().putString("language",value).apply(); toast("Language saved."); }); addButton(voice,"Android voice settings",false,()->{ try { startActivity(new Intent("com.android.settings.TTS_SETTINGS")); } catch(Exception e) { toast("Open text-to-speech settings on your device."); } });
    }
    @Override protected void onPause() { savePosition(); super.onPause(); }
    @Override protected void onDestroy() { if(video!=null) video.stopPlayback(); if(tts!=null) {tts.stop(); tts.shutdown();} handler.removeCallbacksAndMessages(null); super.onDestroy(); }
}
