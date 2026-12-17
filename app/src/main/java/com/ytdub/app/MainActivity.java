package com.ytdub.app;

import android.app.*;
import android.content.*;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.media.MediaPlayer;
import android.speech.tts.UtteranceProgressListener;
import android.speech.tts.Voice;
import android.text.InputType;
import java.io.File;
import java.security.MessageDigest;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import android.os.*;
import android.provider.OpenableColumns;
import android.speech.tts.TextToSpeech;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.util.Locale;

/** Native, dependency-free preview. Media is read through Android content providers. */
public class MainActivity extends Activity implements TextToSpeech.OnInitListener {
    private static final int PICK_VIDEO = 10, PICK_SUBTITLE = 11, PICK_VOSK = 12, EXPORT_SUBTITLE = 13, PICK_BACKGROUND = 14, EXPORT_DUB = 15, EXPORT_VTT = 16;
    private static final int BG=0xff0c1016, PANEL=0xff171e27, LINE=0xff27313d, TEXT=0xffedf3f5, MUTED=0xff93a3ae, ACCENT=0xffb8f36b;
    private android.content.SharedPreferences prefs;
    private LinearLayout root, body, nav;
    private VideoView video;
    private android.webkit.WebView youtubePlayer;
    private String youtubeVideoId;
    private Uri current;
    private TextToSpeech tts;
    private boolean ttsReady;
    private String page="Home";
    private final Handler handler = new Handler(Looper.getMainLooper());
    private long downloadId = -1;
    private Runnable transferRefresh,modelStatsRefresh;
    private long transferPreviousBytes,transferPreviousTime;
    private boolean prepared;
    private final ExecutorService network = Executors.newSingleThreadExecutor();
    private final ExecutorService libraryLoader = Executors.newFixedThreadPool(2);
    private final ExecutorService processing = Executors.newSingleThreadExecutor();
    private boolean speechBusy;
    private Dialog fullscreenDialog;
    private MediaPlayer videoPlayer;
    private MediaPlayer background;
    private boolean pipStarting;
    private boolean autoStartNext;
    private MediaPlayer dub;
    private LocalMediaServer mediaServer;
    private TimedDubPlayer timedDub;
    private SecureKeyStore secure;
    private boolean generating;
    private TextView captions,modelImportStatus;
    private Switch dubToggle;
    private java.util.List<SubtitleService.Cue> cues = java.util.Collections.emptyList();
    private java.util.List<SubtitleService.Cue> originalCues = java.util.Collections.emptyList();
    private final Runnable syncDub = new Runnable() { public void run() {
        if(video==null || !prepared) return;
        try {
            if(captions!=null) {long time=Math.max(0,video.getCurrentPosition()-prefs.getInt("caption_delay",0));String orig=prefs.getBoolean("original_captions",false)?SubtitleService.at(originalCues,time):"";String trans=prefs.getBoolean("captions",true)?SubtitleService.at(cues,time):"";captions.setText(orig.isEmpty()?trans:trans.isEmpty()?orig:orig+"\n"+trans);}
            if(timedDub!=null) {try {timedDub.sync(video.getCurrentPosition(),video.isPlaying(),prefs.getFloat("speed",1f));} catch(Exception e) {timedDub.release(); timedDub=null; toast("Unable to play timed speech: "+e.getMessage());}}
            if(background!=null) {
                int position=video.getCurrentPosition();if(video.isPlaying()&&position<background.getDuration()){if(Math.abs(background.getCurrentPosition()-position)>450)background.seekTo(position);if(!background.isPlaying()){background.start();try{background.setPlaybackParams(background.getPlaybackParams().setSpeed(prefs.getFloat("speed",1f)));}catch(Exception ignored){}}}else if(background.isPlaying())background.pause();
            }
            if(dub!=null) {
                int position=video.getCurrentPosition();
                if(video.isPlaying() && position<dub.getDuration()) {
                    if(Math.abs(dub.getCurrentPosition()-position)>450) dub.seekTo(position);
                    if(!dub.isPlaying()) { dub.start(); try { dub.setPlaybackParams(dub.getPlaybackParams().setSpeed(prefs.getFloat("speed",1f))); } catch(Exception ignored) {} }
                } else if(dub.isPlaying()) dub.pause();
            }
        } catch(IllegalStateException ignored) {}
        handler.postDelayed(this,100);
    }};

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        prefs=getSharedPreferences("studio", MODE_PRIVATE);
        secure=new SecureKeyStore(this);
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
        savePosition(); if(youtubePlayer!=null){youtubePlayer.stopLoading();youtubePlayer.destroy();youtubePlayer=null;} if(fullscreenDialog!=null)fullscreenDialog.dismiss(); if(modelStatsRefresh!=null){handler.removeCallbacks(modelStatsRefresh);modelStatsRefresh=null;} if(transferRefresh!=null){handler.removeCallbacks(transferRefresh);transferRefresh=null;} if(mediaServer!=null){mediaServer.close();mediaServer=null;} handler.removeCallbacks(syncDub); modelImportStatus=null; captions=null; dubToggle=null; releaseBackground(); cues=java.util.Collections.emptyList(); originalCues=java.util.Collections.emptyList(); releaseDub(); videoPlayer=null; if(video!=null) { video.stopPlayback(); video=null; } prepared=false;
        page=dest; root=column(); root.setBackgroundColor(BG); setContentView(root);
        LinearLayout top=new LinearLayout(this); top.setGravity(Gravity.CENTER_VERTICAL); top.setPadding(dp(20),dp(18),dp(20),dp(14));
        TextView brand=text("◉  DUB STUDIO",16,TEXT); brand.setTypeface(null,Typeface.BOLD); top.addView(brand,new LinearLayout.LayoutParams(0,-2,1)); TextView badge=text("ANDROID  /  PREVIEW",10,ACCENT); top.addView(badge); root.addView(top);
        HorizontalScrollView scrollNav=new HorizontalScrollView(this); scrollNav.setHorizontalScrollBarEnabled(false); nav=new LinearLayout(this); nav.setPadding(dp(12),0,dp(12),dp(8)); scrollNav.addView(nav); root.addView(scrollNav);
        for(String n:new String[]{"Home","Dub Video","Downloads","Library","Offline Models","Settings"}) { TextView tab=text(n,13,n.equals(dest)?ACCENT:MUTED); tab.setPadding(dp(12),dp(10),dp(12),dp(10)); tab.setOnClickListener(v->show(n)); nav.addView(tab); }
        View divider=new View(this); divider.setBackgroundColor(LINE); root.addView(divider,new LinearLayout.LayoutParams(-1,dp(1)));
        ScrollView scroll=new ScrollView(this); scroll.setFillViewport(true); body=column(); body.setPadding(dp(20),dp(24),dp(20),dp(40)); scroll.addView(body); root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        switch(dest) { case "YouTube": youtubeScreen(); break; case "Dub Video": player(); break; case "Downloads": downloads(); break; case "Library": library(); break; case "Offline Models": models(); break; case "Settings": settings(); break; default: home(); }
    }
    private void pick() { Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT); i.addCategory(Intent.CATEGORY_OPENABLE); i.setType("video/*"); i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION); startActivityForResult(i,PICK_VIDEO); }
    @Override protected void onActivityResult(int request,int result,Intent data) { super.onActivityResult(request,result,data);
        if(request==EXPORT_DUB && result==RESULT_OK && data!=null && data.getData()!=null && current!=null){
            String key=current.toString();Uri destination=data.getData();toast("Exporting audio…");processing.execute(()->{try(java.io.OutputStream out=getContentResolver().openOutputStream(destination,"wt")){
                if(out==null)throw new java.io.IOException("Cannot open destination");String dir=prefs.getString("timed_dir:"+key,""),json=prefs.getString("timed_manifest:"+key,"");
                if(!dir.isEmpty()&&!json.isEmpty()){if(!dir.startsWith("timed-")||dir.contains("/"))throw new java.io.IOException("Invalid track location");JSONArray manifest=new JSONArray(json);java.util.List<WavDubExporter.Segment> segments=new java.util.ArrayList<>();for(int i=0;i<manifest.length();i++){JSONObject item=manifest.getJSONObject(i);segments.add(new WavDubExporter.Segment(item.getLong("start"),item.getLong("end"),new File(new File(getFilesDir(),dir),i+".wav")));}WavDubExporter.export(segments,out);}
                else{File source=dubFile(key);if(!source.isFile())throw new java.io.IOException("No speech track found");try(java.io.InputStream in=new java.io.FileInputStream(source)){byte[] b=new byte[65536];int n;while((n=in.read(b))!=-1)out.write(b,0,n);}}
                runOnUiThread(()->toast("Dubbed audio exported."));
            }catch(Exception e){runOnUiThread(()->toast("Export failed: "+e.getMessage()));}});return;
        }
        if(request==PICK_BACKGROUND && result==RESULT_OK && data!=null && data.getData()!=null && current!=null) {
            Uri audio=data.getData();try{getContentResolver().takePersistableUriPermission(audio,Intent.FLAG_GRANT_READ_URI_PERMISSION);}catch(SecurityException e){toast("The provider did not grant persistent access.");}
            prefs.edit().putString("background:"+current,audio.toString()).putBoolean("background_enabled:"+current,true).apply();show("Dub Video");toast("Background audio linked. Ensure it starts at the same time as the video.");return;
        }
        if(request==PICK_VOSK && result==RESULT_OK && data!=null && data.getData()!=null){
            if(speechBusy){toast("Another speech operation is running.");return;} speechBusy=true; Uri selected=data.getData(); toast("Importing and validating speech model. Keep the app open.");
            processing.execute(()->{try {VoskModelManager.install(getApplicationContext(),selected,prefs.getString("vosk_sha256",""),message->runOnUiThread(()->{if(modelImportStatus!=null)modelImportStatus.setText(message);}));runOnUiThread(()->{speechBusy=false;toast("Speech model installed.");if("Offline Models".equals(page))show(page);});}catch(Exception e){runOnUiThread(()->{speechBusy=false;toast("Model import failed: "+e.getMessage());});}});return;
        }
        if((request==EXPORT_SUBTITLE||request==EXPORT_VTT) && result==RESULT_OK && data!=null && data.getData()!=null && current!=null) {
            try(java.io.OutputStream out=getContentResolver().openOutputStream(data.getData(),"wt")){if(out==null)throw new java.io.IOException("Cannot open export file");out.write((request==EXPORT_VTT?SubtitleService.formatVtt(cues):SubtitleService.format(cues)).getBytes(java.nio.charset.StandardCharsets.UTF_8));toast("Captions exported.");}catch(Exception e){toast("Export failed: "+e.getMessage());}return;
        }
        if(request==PICK_SUBTITLE && result==RESULT_OK && data!=null && data.getData()!=null && current!=null) {
            try(java.io.InputStream in=getContentResolver().openInputStream(data.getData()); java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream()) {
                if(in==null) throw new java.io.IOException("Cannot open file"); byte[] buf=new byte[8192]; int n,total=0; while((n=in.read(buf))!=-1){total+=n;if(total>1024*1024)throw new java.io.IOException("Subtitle is larger than 1 MB");out.write(buf,0,n);} String content=out.toString("UTF-8"); cues=SubtitleService.parse(content); originalCues=new java.util.ArrayList<>(cues); prefs.edit().putString("subtitle:"+current,content).putString("original_subtitle:"+current,content).apply(); toast("Subtitles imported: "+cues.size()+" cues.");
            }catch(Exception e){toast("Could not import subtitles: "+e.getMessage());} return;
        }
        if(request==PICK_VIDEO && result==RESULT_OK && data!=null && data.getData()!=null) { Uri u=data.getData(); try { getContentResolver().takePersistableUriPermission(u,Intent.FLAG_GRANT_READ_URI_PERMISSION); } catch(SecurityException e) { toast("This provider did not grant persistent access."); } open(u,displayName(u)); } }
    private String displayName(Uri u) { try(Cursor c=getContentResolver().query(u,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)) { if(c!=null&&c.moveToFirst()) return c.getString(0); } catch(Exception ignored) {} return "Video"; }
    private JSONArray entries() { try { return new JSONArray(prefs.getString("library","[]")); } catch(Exception e) { return new JSONArray(); } }
    private void open(Uri uri,String name) { savePosition(); if(video!=null){video.stopPlayback();video=null;prepared=false;} current=uri; JSONArray old=entries(), next=new JSONArray(); try { JSONObject o=new JSONObject(); o.put("uri",uri.toString()); o.put("name",name); next.put(o); for(int i=0;i<old.length();i++) if(!uri.toString().equals(old.getJSONObject(i).optString("uri"))) next.put(old.getJSONObject(i)); } catch(JSONException ignored) {} prefs.edit().putString("library",next.toString()).putString("current",uri.toString()).apply(); show("Dub Video"); }
    private void home() {
        title("Your creative workspace","Make every story travel.","A quieter place to watch, write and prepare your next dub.");
        LinearLayout c=card(body); label(c,"START WITH A VIDEO",11,ACCENT); gap(c,10); label(c,"Bring your own media",21,TEXT); gap(c,7); label(c,"Open a local video for offline playback, or visit a YouTube link in its official player.",14,MUTED);
        addButton(c,"Open a video file  ↗",true,this::pick); gap(c,15); EditText url=input("Paste a YouTube URL"); c.addView(url,new LinearLayout.LayoutParams(-1,dp(48))); TextView metadataStatus=text("",13,MUTED); gap(c,10);c.addView(metadataStatus); ImageView thumbnail=new ImageView(this); thumbnail.setAdjustViewBounds(true); c.addView(thumbnail,new LinearLayout.LayoutParams(-1,-2));
        addButton(c,"Fetch video information",true,()->fetchYoutubeInfo(url.getText().toString().trim(),metadataStatus,thumbnail));
        addButton(c,"Watch embedded",false,()->{try{youtubeVideoId=YouTubeMetadataService.videoId(url.getText().toString().trim());show("YouTube");}catch(IllegalArgumentException e){toast(e.getMessage());}});
        addButton(c,"Open on YouTube",false,()->openYoutube(url.getText().toString().trim()));
        gap(body,22); LinearLayout info=card(body); label(info,"✦  PREVIEW BUILD",11,ACCENT); gap(info,9); label(info,"Translate and create a voice track",17,TEXT); gap(info,6); label(info,"Provide a transcript, translate with NVIDIA, then generate speech on your device. Use an imported speech model to transcribe locally, or configure NVIDIA for cloud processing.",14,MUTED); addButton(info,"Explore your library  →",false,()->show("Library"));
    }
    private void fetchYoutubeInfo(String url,TextView status,ImageView thumbnail) {
        try{YouTubeMetadataService.videoId(url);}catch(Exception e){toast(e.getMessage());return;}
        status.setText("Fetching public video information…"); thumbnail.setImageDrawable(null);
        network.execute(()->{try{YouTubeMetadataService.Metadata info=YouTubeMetadataService.fetch(url);android.graphics.Bitmap image=null;
            try{byte[] bytes=YouTubeMetadataService.thumbnail(info.thumbnail);android.graphics.BitmapFactory.Options o=new android.graphics.BitmapFactory.Options();o.inSampleSize=2;image=android.graphics.BitmapFactory.decodeByteArray(bytes,0,bytes.length,o);}catch(Exception ignored){}
            final android.graphics.Bitmap result=image;runOnUiThread(()->{if(!isFinishing()&&!isDestroyed()){status.setText(info.title+"\n"+info.author+"\nDuration and audio tracks are not provided by YouTube oEmbed. Use the official player for streaming.");if(result!=null)thumbnail.setImageBitmap(result);}});
        }catch(Exception e){runOnUiThread(()->status.setText("Could not fetch video information: "+e.getMessage()));}});
    }
    @SuppressWarnings("SetJavaScriptEnabled") private void youtubeScreen(){
        title("Official streaming","Watch on YouTube","Embedded playback depends on YouTube and the video's embedding settings.");
        if(youtubeVideoId==null){show("Home");return;}
        LinearLayout card=card(body);youtubePlayer=new android.webkit.WebView(this);youtubePlayer.setBackgroundColor(Color.BLACK);android.webkit.WebSettings settings=youtubePlayer.getSettings();settings.setJavaScriptEnabled(true);settings.setDomStorageEnabled(true);settings.setAllowFileAccess(false);settings.setAllowContentAccess(false);settings.setMixedContentMode(android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW);settings.setMediaPlaybackRequiresUserGesture(true);android.webkit.CookieManager.getInstance().setAcceptThirdPartyCookies(youtubePlayer,false);
        youtubePlayer.setWebViewClient(new android.webkit.WebViewClient(){@Override public boolean shouldOverrideUrlLoading(android.webkit.WebView view,android.webkit.WebResourceRequest request){Uri u=request.getUrl();String host=u.getHost();if(!"https".equalsIgnoreCase(u.getScheme())||host==null)return true;host=host.toLowerCase(Locale.ROOT);return !(host.equals("youtube.com")||host.endsWith(".youtube.com")||host.equals("youtube-nocookie.com")||host.endsWith(".youtube-nocookie.com"));}});
        youtubePlayer.setWebChromeClient(new android.webkit.WebChromeClient());card.addView(youtubePlayer,new LinearLayout.LayoutParams(-1,dp(230)));youtubePlayer.loadUrl("https://www.youtube-nocookie.com/embed/"+youtubeVideoId+"?playsinline=1");gap(card,10);label(card,"Streaming only. If embedding is unavailable, use YouTube. To dub, import an authorized local copy.",13,MUTED);addButton(card,"Open in YouTube",false,()->openYoutube("https://www.youtube.com/watch?v="+youtubeVideoId));addButton(card,"Open an authorized local copy",false,this::pick);
    }
    private void openYoutube(String value) {try {String id=YouTubeMetadataService.videoId(value);startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("https://www.youtube.com/watch?v="+id)));}catch(IllegalArgumentException e){toast(e.getMessage());}catch(Exception e){toast("No app available to open this link.");}}
    private void player() {
        title("Studio / Player","Your dubbing workspace","Play your media and work with transcript notes.");
        if(current==null) { String saved=prefs.getString("current",null); if(saved!=null) current=Uri.parse(saved); }
        if(current==null) { LinearLayout c=card(body); label(c,"No video selected",18,TEXT); label(c,"Choose a video to start watching.",14,MUTED); addButton(c,"Open a video file",true,this::pick); return; }
        LinearLayout c=card(body); label(c,displayName(current),16,TEXT); gap(c,12);
        video=new VideoView(this); video.setBackgroundColor(Color.BLACK); c.addView(video,new LinearLayout.LayoutParams(-1,dp(210))); captions=text("",prefs.getInt("caption_size",16),prefs.getInt("caption_color",TEXT)); captions.setGravity(Gravity.CENTER); captions.setPadding(dp(8),dp(6),dp(8),dp(6)); captions.setBackgroundColor((prefs.getInt("caption_opacity",100)*255/100)<<24); c.addView(captions,new LinearLayout.LayoutParams(-1,-2)); try {String sub=prefs.getString("subtitle:"+current,""); if(!sub.isEmpty()) cues=SubtitleService.parse(sub); String original=prefs.getString("original_subtitle:"+current,"");if(!original.isEmpty())originalCues=SubtitleService.parse(original);} catch(Exception ignored) {} applyCaptionAppearance(); MediaController mc=new MediaController(this); mc.setAnchorView(video); video.setMediaController(mc);
        Uri playing=current; video.setOnPreparedListener(mp->{ videoPlayer=mp; prepared=true; video.setBackgroundColor(Color.TRANSPARENT); int pos=prefs.getInt("pos:"+playing,0); if(pos>0) video.seekTo(pos); float volume=prefs.getBoolean("audio",true)?prefs.getInt("original_volume",100)/100f:0f; mp.setVolume(volume,volume); try { mp.setPlaybackParams(mp.getPlaybackParams().setSpeed(prefs.getFloat("speed",1f))); } catch(Exception ignored) {} loadDub(); loadBackground(); handler.removeCallbacks(syncDub); handler.post(syncDub); if(autoStartNext){autoStartNext=false;video.start();} });
        video.setOnErrorListener((mp,what,extra)->{ prepared=false; if(mediaServer!=null){mediaServer.close();mediaServer=null;toast("Local streaming unavailable; trying direct playback.");video.setVideoURI(current);} else toast("Unable to play this video. Check file access and format."); return true; }); try {mediaServer=new LocalMediaServer(new ContentMediaSource(this,current));video.setVideoURI(Uri.parse(mediaServer.url()));} catch(Exception e){video.setVideoURI(current);toast("Using direct playback: file provider does not support local range streaming.");}
        addButton(c,"Play / pause",true,()->{ if(video!=null) { if(video.isPlaying()) video.pause(); else video.start(); } });
        LinearLayout row=new LinearLayout(this); c.addView(row); Button back=button("−10 sec",false,()->seek(-10000)); Button forward=button("+10 sec",false,()->seek(10000)); LinearLayout.LayoutParams rp=new LinearLayout.LayoutParams(0,dp(44),1); rp.setMargins(0,dp(8),dp(5),0); row.addView(back,rp); LinearLayout.LayoutParams rp2=new LinearLayout.LayoutParams(0,dp(44),1); rp2.setMargins(dp(5),dp(8),0,0); row.addView(forward,rp2);
        gap(c,12);label(c,"Original audio volume",13,TEXT);SeekBar volumeControl=new SeekBar(this);volumeControl.setMax(100);volumeControl.setProgress(prefs.getInt("original_volume",100));c.addView(volumeControl);volumeControl.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onProgressChanged(SeekBar b,int n,boolean user){if(!user)return;prefs.edit().putInt("original_volume",n).apply();if(videoPlayer!=null&&prefs.getBoolean("audio",true))try{videoPlayer.setVolume(n/100f,n/100f);}catch(Exception ignored){}}public void onStartTrackingTouch(SeekBar b){}public void onStopTrackingTouch(SeekBar b){}});
        addButton(c,"Fullscreen",false,this::openFullscreen);
        addButton(c,"Select embedded audio track",false,this::selectAudioTrack);
        if(android.os.Build.VERSION.SDK_INT>=26 && getPackageManager().hasSystemFeature(android.content.pm.PackageManager.FEATURE_PICTURE_IN_PICTURE))addButton(c,"Picture-in-picture",false,()->{if(!prepared){toast("Load a video first.");return;}try{pipStarting=true;boolean ok=enterPictureInPictureMode(new android.app.PictureInPictureParams.Builder().setAspectRatio(new android.util.Rational(16,9)).build());if(!ok){pipStarting=false;toast("Picture-in-picture is unavailable.");}}catch(Exception e){pipStarting=false;toast("Picture-in-picture is unavailable on this device.");}});
        gap(c,12); label(c,"Use the player controls to seek. Playback position is saved on leaving.",12,MUTED);
        Switch captionToggle=new Switch(this); captionToggle.setText("Show current / translated captions"); captionToggle.setTextColor(TEXT); captionToggle.setChecked(prefs.getBoolean("captions",true)); captionToggle.setOnCheckedChangeListener((b,checked)->prefs.edit().putBoolean("captions",checked).apply()); c.addView(captionToggle);
        Switch originalToggle=new Switch(this);originalToggle.setText("Show original captions (dual if both enabled)");originalToggle.setTextColor(TEXT);originalToggle.setChecked(prefs.getBoolean("original_captions",false));originalToggle.setOnCheckedChangeListener((b,checked)->prefs.edit().putBoolean("original_captions",checked).apply());c.addView(originalToggle);
        addButton(c,"Caption appearance and timing",false,this::captionSettings);
        TextView captionStatus=text("",12,MUTED); c.addView(captionStatus);
        addButton(c,"Start automatic dub",true,()->chooseAutomaticMode(captionStatus));
        addButton(c,"Transcribe video offline",true,()->transcribeVideo(captionStatus));
        addButton(c,"Transcribe with NVIDIA (online)",false,()->new AlertDialog.Builder(this).setTitle("Send audio to NVIDIA?").setMessage("The selected video's audio will be sent to NVIDIA in short chunks, which may consume quota. The video is not uploaded. Captions will have approximate chunk timings.").setNegativeButton("Cancel",null).setPositiveButton("Transcribe",(d,w)->transcribeNvidia(captionStatus)).show());
        addButton(c,"Import SRT / VTT captions",false,()->{Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);i.setType("*/*");startActivityForResult(i,PICK_SUBTITLE);});
        addButton(c,"Edit timed captions",false,()->{
            if(cues.isEmpty()){toast("Import or transcribe captions first.");return;}
            EditText editor=input("SRT captions");editor.setSingleLine(false);editor.setMinLines(10);editor.setGravity(Gravity.TOP);editor.setText(SubtitleService.format(cues));
            new AlertDialog.Builder(this).setTitle("Edit captions (SRT)").setView(editor).setNegativeButton("Cancel",null).setPositiveButton("Save",(d,w)->{try{String text=editor.getText().toString();java.util.List<SubtitleService.Cue> updated=SubtitleService.parse(text);prefs.edit().putString("subtitle:"+current,text).apply();cues=updated;toast("Captions saved.");}catch(Exception e){toast("Invalid captions: "+e.getMessage());}}).show();
        });
        addButton(c,"Export captions as SRT",false,()->{if(cues.isEmpty()){toast("No captions to export.");return;}Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);i.setType("application/x-subrip");i.putExtra(Intent.EXTRA_TITLE,"captions.srt");startActivityForResult(i,EXPORT_SUBTITLE);});
        addButton(c,"Export captions as VTT",false,()->{if(cues.isEmpty()){toast("No captions to export.");return;}Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);i.setType("text/vtt");i.putExtra(Intent.EXTRA_TITLE,"captions.vtt");startActivityForResult(i,EXPORT_VTT);});
        addButton(c,"Translate captions on device",false,()->offlineCaptions(captionStatus));
        addButton(c,"Translate imported captions with NVIDIA",false,()->translateCaptions(captionStatus));
        addButton(c,"Restore original captions",false,()->{String sub=prefs.getString("original_subtitle:"+current,""); try{cues=SubtitleService.parse(sub);prefs.edit().putString("subtitle:"+current,sub).apply();toast("Original captions restored.");}catch(Exception e){toast("Import captions first.");}});
        addButton(c,"Choose another video",false,this::pick);
        gap(body,20); LinearLayout notes=card(body); label(notes,"TRANSCRIPT NOTES",11,ACCENT); gap(notes,8); label(notes,"Original & translation",19,TEXT); gap(notes,6); label(notes,"Import timed captions above and translate them if needed, then generate a timed offline dub. You can also translate and speak untimed notes below.",13,MUTED); gap(notes,12);
        EditText original=input("Original transcript"); original.setSingleLine(false); original.setMinLines(3); notes.addView(original,new LinearLayout.LayoutParams(-1,-2)); gap(notes,10); EditText translated=input("Translated transcript"); translated.setSingleLine(false); translated.setMinLines(3); notes.addView(translated,new LinearLayout.LayoutParams(-1,-2)); String key=current.toString(); original.setText(prefs.getString("original:"+key,"")); translated.setText(prefs.getString("translated:"+key,""));
        addButton(notes,"Save notes",false,()->{ prefs.edit().putString("original:"+key,original.getText().toString()).putString("translated:"+key,translated.getText().toString()).apply(); toast("Notes saved on this device."); });
        TextView aiStatus=text("",12,MUTED); gap(notes,10); notes.addView(aiStatus);
        addButton(notes,"Translate notes on device",true,()->offlineNotes(original,translated,aiStatus));
        addButton(notes,"Translate with NVIDIA",false,()->translate(original,translated,aiStatus,key));
        addButton(notes,"Generate timed offline dub from captions",true,()->generateTimedDub(key,aiStatus));
        addButton(notes,"Generate timed NVIDIA speech (online)",false,()->new AlertDialog.Builder(this).setTitle("Send captions to NVIDIA?").setMessage("Each caption will be sent to NVIDIA for speech generation and may consume your quota. The video is not uploaded.").setNegativeButton("Cancel",null).setPositiveButton("Generate",(d,w)->generateNvidiaDub(key,aiStatus)).show());
        addButton(notes,"Generate untimed speech from notes",false,()->generateDub(translated.getText().toString(),key,aiStatus));
        addButton(notes,"Export dubbed audio as WAV",false,()->{if(prefs.getString("timed_dir:"+key,"").isEmpty()&&!dubFile(key).isFile()){toast("Generate a speech track first.");return;}Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);i.setType("audio/wav");i.putExtra(Intent.EXTRA_TITLE,"dubbed-audio.wav");startActivityForResult(i,EXPORT_DUB);});
        addButton(notes,"Import background audio track",false,()->{Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);i.setType("audio/*");i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);startActivityForResult(i,PICK_BACKGROUND);});
        Switch backgroundToggle=new Switch(this);backgroundToggle.setText("Play imported background audio");backgroundToggle.setTextColor(TEXT);backgroundToggle.setChecked(prefs.getBoolean("background_enabled:"+key,false));backgroundToggle.setOnCheckedChangeListener((b,on)->{prefs.edit().putBoolean("background_enabled:"+key,on).apply();if(on)loadBackground();else releaseBackground();});gap(notes,12);notes.addView(backgroundToggle);
        addButton(notes,"Remove background audio reference",false,()->{releaseBackground();prefs.edit().remove("background:"+key).putBoolean("background_enabled:"+key,false).apply();backgroundToggle.setChecked(false);toast("Background reference removed; source file was not deleted.");});
        addButton(notes,"Delete generated speech track",false,()->{ releaseDub(); File f=dubFile(key); if(!f.exists() || f.delete()) { deleteTimedDub(key); prefs.edit().putBoolean("dub:"+key,false).apply(); toast("Generated track removed."); } else toast("Could not remove generated track."); });
        Switch dubbed=new Switch(this); dubToggle=dubbed; dubbed.setText("Play generated speech track"); dubbed.setTextColor(TEXT); dubbed.setChecked(prefs.getBoolean("dub:"+key,false)); dubbed.setOnCheckedChangeListener((b,enabled)->{ prefs.edit().putBoolean("dub:"+key,enabled).apply(); if(enabled) loadDub(); else releaseDub(); }); gap(notes,12); notes.addView(dubbed);
        addButton(notes,"Read translated text",false,()->{ if(generating){toast("Speech generation is in progress.");return;} if(!ttsReady) { toast("Text-to-speech is not ready. Install a voice in Android settings."); return; } String lang=prefs.getString("language","en"); int result=tts.setLanguage(Locale.forLanguageTag(lang)); if(result==TextToSpeech.LANG_MISSING_DATA||result==TextToSpeech.LANG_NOT_SUPPORTED) { toast("Install a compatible voice in Android text-to-speech settings."); return; } String content=translated.getText().toString().trim(); if(content.isEmpty()) { toast("Add translated text first."); return; } tts.speak(content,TextToSpeech.QUEUE_FLUSH,null,"translation"); }); addButton(notes,"Stop reading",false,()->{if(generating)toast("Speech generation is in progress.");else tts.stop();});
    }
    private void openFullscreen(){
        if(video==null||fullscreenDialog!=null)return; final VideoView player=video;final TextView subtitle=captions;
        if(!(player.getParent() instanceof android.view.ViewGroup)||subtitle==null||!(subtitle.getParent() instanceof android.view.ViewGroup))return;
        final android.view.ViewGroup parent=(android.view.ViewGroup)player.getParent(),subtitleParent=(android.view.ViewGroup)subtitle.getParent();final int videoIndex=parent.indexOfChild(player),captionIndex=subtitleParent.indexOfChild(subtitle);final android.view.ViewGroup.LayoutParams vp=player.getLayoutParams(),sp=subtitle.getLayoutParams();
        parent.removeView(player);subtitleParent.removeView(subtitle);
        Dialog dialog=new Dialog(this,android.R.style.Theme_Black_NoTitleBar_Fullscreen);fullscreenDialog=dialog;FrameLayout frame=new FrameLayout(this);frame.setBackgroundColor(Color.BLACK);frame.addView(player,new FrameLayout.LayoutParams(-1,-1,Gravity.CENTER));
        FrameLayout.LayoutParams cp=new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL);cp.bottomMargin=dp(60);frame.addView(subtitle,cp);
        Button close=button("Exit fullscreen",false,dialog::dismiss);FrameLayout.LayoutParams bp=new FrameLayout.LayoutParams(-2,dp(44),Gravity.TOP|Gravity.END);bp.setMargins(dp(8),dp(8),dp(8),dp(8));frame.addView(close,bp);dialog.setContentView(frame);
        dialog.setOnDismissListener(d->{frame.removeView(player);frame.removeView(subtitle);if(parent==subtitleParent&&captionIndex<videoIndex){subtitleParent.addView(subtitle,Math.min(captionIndex,subtitleParent.getChildCount()),sp);parent.addView(player,Math.min(videoIndex,parent.getChildCount()),vp);}else{parent.addView(player,Math.min(videoIndex,parent.getChildCount()),vp);subtitleParent.addView(subtitle,Math.min(captionIndex,subtitleParent.getChildCount()),sp);}fullscreenDialog=null;});dialog.show();
    }
    private void selectAudioTrack() {
        if(videoPlayer==null||!prepared){toast("Wait for the video to load.");return;}
        try{MediaPlayer.TrackInfo[] tracks=videoPlayer.getTrackInfo();java.util.List<Integer> indices=new java.util.ArrayList<>();java.util.List<String> labels=new java.util.ArrayList<>();for(int i=0;i<tracks.length;i++)if(tracks[i].getTrackType()==MediaPlayer.TrackInfo.MEDIA_TRACK_TYPE_AUDIO){indices.add(i);String language=tracks[i].getLanguage();labels.add("Audio "+indices.size()+(language==null||language.equals("und")?"":" · "+language));}
            if(indices.isEmpty()){toast("No selectable embedded audio tracks were found.");return;}new AlertDialog.Builder(this).setTitle("Audio track").setItems(labels.toArray(new String[0]),(d,n)->{try{videoPlayer.selectTrack(indices.get(n));toast("Audio track selected.");}catch(Exception e){toast("This audio track cannot be selected.");}}).setNegativeButton("Cancel",null).show();
        }catch(Exception e){toast("This player does not expose selectable tracks.");}
    }
    @Override public void onPictureInPictureModeChanged(boolean inPip,android.content.res.Configuration configuration){super.onPictureInPictureModeChanged(inPip,configuration);pipStarting=false;}
    @Override public boolean onKeyDown(int key,android.view.KeyEvent event){if(video!=null&&prepared){if(key==android.view.KeyEvent.KEYCODE_SPACE||key==android.view.KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE){if(video.isPlaying())video.pause();else video.start();return true;}if(key==android.view.KeyEvent.KEYCODE_DPAD_LEFT){seek(-10000);return true;}if(key==android.view.KeyEvent.KEYCODE_DPAD_RIGHT){seek(10000);return true;}}return super.onKeyDown(key,event);}
    private void applyCaptionAppearance(){
        if(captions==null)return;captions.setTextSize(prefs.getInt("caption_size",16));captions.setTextColor(prefs.getInt("caption_color",TEXT));captions.setBackgroundColor((prefs.getInt("caption_opacity",100)*255/100)<<24);
        int font=prefs.getInt("caption_font",0);captions.setTypeface(font==1?Typeface.SERIF:font==2?Typeface.MONOSPACE:Typeface.SANS_SERIF);
        if(fullscreenDialog==null&&video!=null&&captions.getParent()==video.getParent()&&video.getParent() instanceof android.view.ViewGroup){android.view.ViewGroup parent=(android.view.ViewGroup)video.getParent();android.view.ViewGroup.LayoutParams p=captions.getLayoutParams();parent.removeView(captions);int index=parent.indexOfChild(video)+(prefs.getInt("caption_position",0)==0?1:0);parent.addView(captions,Math.min(index,parent.getChildCount()),p);}
    }
    private void captionSettings() {
        LinearLayout panel=column();panel.setPadding(dp(16),dp(10),dp(16),dp(5));
        TextView sizeLabel=text("Font size",14,TEXT);panel.addView(sizeLabel);SeekBar size=new SeekBar(this);size.setMax(28);size.setProgress(Math.max(0,prefs.getInt("caption_size",16)-12));panel.addView(size);
        TextView opacityLabel=text("Background opacity",14,TEXT);panel.addView(opacityLabel);SeekBar opacity=new SeekBar(this);opacity.setMax(100);opacity.setProgress(prefs.getInt("caption_opacity",100));panel.addView(opacity);
        label(panel,"Caption color",14,TEXT);Spinner color=new Spinner(this);String[] colors={"White","Yellow","Cyan"};int[] values={TEXT,Color.YELLOW,Color.CYAN};color.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,colors));int selected=0;for(int i=0;i<values.length;i++)if(values[i]==prefs.getInt("caption_color",TEXT))selected=i;color.setSelection(selected);panel.addView(color);
        label(panel,"Font",14,TEXT);Spinner fontChoice=new Spinner(this);String[] fonts={"Sans serif","Serif","Monospace"};fontChoice.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,fonts));fontChoice.setSelection(Math.max(0,Math.min(2,prefs.getInt("caption_font",0))));panel.addView(fontChoice);
        label(panel,"Position in player",14,TEXT);Spinner position=new Spinner(this);String[] positions={"Below video","Above video"};position.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,positions));position.setSelection(Math.max(0,Math.min(1,prefs.getInt("caption_position",0))));panel.addView(position);
        label(panel,"Timing delay in milliseconds (negative = earlier)",14,TEXT);EditText delay=input("0");delay.setInputType(InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_SIGNED);delay.setText(String.valueOf(prefs.getInt("caption_delay",0)));panel.addView(delay);
        new AlertDialog.Builder(this).setTitle("Caption settings").setView(panel).setNegativeButton("Cancel",null).setPositiveButton("Save",(d,w)->{try{int ms=Integer.parseInt(delay.getText().toString());if(ms< -60000||ms>60000)throw new NumberFormatException();int font=12+size.getProgress(),alpha=opacity.getProgress(),tint=values[color.getSelectedItemPosition()];prefs.edit().putInt("caption_size",font).putInt("caption_opacity",alpha).putInt("caption_color",tint).putInt("caption_delay",ms).putInt("caption_font",fontChoice.getSelectedItemPosition()).putInt("caption_position",position.getSelectedItemPosition()).apply();applyCaptionAppearance();toast("Caption settings saved.");}catch(NumberFormatException e){toast("Enter a timing delay between -60000 and 60000 ms.");}}).show();
    }
    private void seek(int delta) { if(video!=null&&prepared) video.seekTo(Math.max(0,Math.min(video.getDuration(),video.getCurrentPosition()+delta))); }
    private void savePosition() { if(video!=null&&current!=null&&prepared) { try { prefs.edit().putInt("pos:"+current,video.getCurrentPosition()).apply(); } catch(Exception ignored) {} } }
    private void library() {
        title("Collection","Media library","Your videos, captions and generated tracks."); JSONArray entries=entries();
        if(entries.length()==0){LinearLayout c=card(body);label(c,"Your library is empty",18,TEXT);label(c,"Open a video to add it here.",14,MUTED);addButton(c,"Open video",true,this::pick);return;}
        for(int i=0;i<entries.length();i++) {
            JSONObject item=entries.optJSONObject(i);if(item==null)continue;String u=item.optString("uri"),name=item.optString("name","Video");Uri uri=Uri.parse(u);
            LinearLayout c=card(body);ImageView thumb=new ImageView(this);thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);thumb.setBackgroundColor(BG);c.addView(thumb,new LinearLayout.LayoutParams(-1,dp(140)));gap(c,10);label(c,name,17,TEXT);gap(c,5);TextView metadata=text("Loading video details…",12,MUTED);c.addView(metadata);
            String source=prefs.getString("source_language","en"),target=prefs.getString("language","en");boolean local=(getPackageName()+".files").equals(uri.getAuthority());boolean timed=!prefs.getString("timed_dir:"+u,"").isEmpty(),speech=timed||dubFile(u).isFile();boolean subtitles=!prefs.getString("subtitle:"+u,"").isEmpty();
            label(c,"Source preference: "+source+" · Target: "+target+"\n"+(local?"App-private download · available offline":"Provider-managed file · offline access depends on provider")+"\n"+(speech?"Dub available":"No generated dub")+" · "+(subtitles?"Captions saved":"No captions"),12,MUTED);
            libraryLoader.execute(()->{android.media.MediaMetadataRetriever retriever=new android.media.MediaMetadataRetriever();try{retriever.setDataSource(getApplicationContext(),uri);String duration=retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION);long ms=duration==null?0:Long.parseLong(duration);android.graphics.Bitmap frame=android.os.Build.VERSION.SDK_INT>=27?retriever.getScaledFrameAtTime(0,android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC,480,270):null;runOnUiThread(()->{metadata.setText(ms>0?String.format(Locale.ROOT,"Duration %d:%02d",ms/60000,(ms/1000)%60):"Duration unavailable");if(frame!=null)thumb.setImageBitmap(frame);});}catch(Exception e){runOnUiThread(()->metadata.setText("File details unavailable; access may have changed."));}finally{try{retriever.release();}catch(Exception ignored){}}});
            addButton(c,"Open",true,()->open(uri,name));
            addButton(c,"Manage generated files",false,()->manageGenerated(u));
            addButton(c,"Remove from library",false,()->{JSONArray old=entries(),next=new JSONArray();for(int j=0;j<old.length();j++){JSONObject entry=old.optJSONObject(j);if(entry!=null&&!u.equals(entry.optString("uri")))next.put(entry);}prefs.edit().putString("library",next.toString()).apply();if(current!=null&&u.equals(current.toString())){current=null;prefs.edit().remove("current").apply();}show("Library");});gap(body,12);
        }
    }
    private void manageGenerated(String key){
        String[] choices={"Delete dubbed audio", "Delete current / translated captions", "Delete original captions", "Delete transcript notes", "Remove background audio reference"};
        new AlertDialog.Builder(this).setTitle("Manage generated files").setItems(choices,(dialog,n)->new AlertDialog.Builder(this).setMessage(choices[n]+"? The original video will not be deleted.").setNegativeButton("Cancel",null).setPositiveButton("Delete",(d,w)->{
            if(n==0){if(current!=null&&key.equals(current.toString()))releaseDub();deleteTimedDub(key);File f=dubFile(key);if(f.exists()&&!f.delete()){toast("Could not delete dubbed audio.");return;}prefs.edit().putBoolean("dub:"+key,false).apply();}
            else if(n==1)prefs.edit().remove("subtitle:"+key).apply();else if(n==2)prefs.edit().remove("original_subtitle:"+key).apply();else if(n==3)prefs.edit().remove("original:"+key).remove("translated:"+key).apply();else{if(current!=null&&key.equals(current.toString()))releaseBackground();prefs.edit().remove("background:"+key).remove("background_enabled:"+key).apply();}
            toast("Removed. Original video is unchanged.");show("Library");
        }).show()).setNegativeButton("Close",null).show();
    }
    private void downloads() {
        title("Transfers","Downloads","Download authorized direct HTTPS videos for offline use.");
        android.content.SharedPreferences transfer=getSharedPreferences(DownloadWorker.PREF,MODE_PRIVATE);
        LinearLayout card=card(body);label(card,"NEW DOWNLOAD",11,ACCENT);gap(card,8);label(card,"Direct video URL",18,TEXT);gap(card,8);label(card,"YouTube and restricted streams are not supported. Download only media you have permission to save.",13,MUTED);gap(card,12);
        EditText url=input("https://example.com/video.mp4");card.addView(url,new LinearLayout.LayoutParams(-1,dp(48)));
        Switch automatic=new Switch(this);automatic.setText("Open automatically after download");automatic.setTextColor(TEXT);automatic.setChecked(prefs.getBoolean("auto_open_download",false));automatic.setOnCheckedChangeListener((b,checked)->prefs.edit().putBoolean("auto_open_download",checked).apply());gap(card,8);card.addView(automatic);
        Switch playOnOpen=new Switch(this);playOnOpen.setText("Start playback when opening a download");playOnOpen.setTextColor(TEXT);playOnOpen.setChecked(prefs.getBoolean("auto_play_download",false));playOnOpen.setOnCheckedChangeListener((b,checked)->prefs.edit().putBoolean("auto_play_download",checked).apply());gap(card,8);card.addView(playOnOpen);
        addButton(card,"Start download",true,()->{
            String value=url.getText().toString().trim(),state=transfer.getString("state","");if(state.equals("running")){toast("Pause or cancel the current transfer first.");return;}if(value.isEmpty()){toast("Enter a direct HTTPS URL.");return;}
            try{java.net.URI parsed=new java.net.URI(value);if(!"https".equalsIgnoreCase(parsed.getScheme())||parsed.getHost()==null||parsed.getUserInfo()!=null){toast("Enter a valid direct HTTPS URL.");return;}}catch(Exception e){toast("Enter a valid direct HTTPS URL.");return;}
            String old=transfer.getString("id","");if(!old.isEmpty())DownloadWorker.partial(this,old).delete();String id=java.util.UUID.randomUUID().toString();
            transfer.edit().clear().putString("id",id).putString("url",value).putString("state","running").putLong("done",0).putLong("total",-1).apply();DownloadWorker.enqueue(this,id,value);transferPreviousBytes=0;transferPreviousTime=0;show("Downloads");
        });
        addButton(card,"Open Android Downloads",false,()->{try{startActivity(new Intent(DownloadManager.ACTION_VIEW_DOWNLOADS));}catch(Exception e){toast("Android Downloads is unavailable.");}});
        gap(body,18);LinearLayout status=card(body);label(status,"CURRENT TRANSFER",11,ACCENT);gap(status,8);
        TextView details=text("",14,TEXT);status.addView(details);ProgressBar bar=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);bar.setMax(1000);gap(status,8);status.addView(bar,new LinearLayout.LayoutParams(-1,dp(8)));
        LinearLayout actions=column();status.addView(actions);final String[] shown={""};
        transferRefresh=new Runnable(){public void run(){
            if(!"Downloads".equals(page))return;String state=transfer.getString("state","");String id=transfer.getString("id","");long bytes=transfer.getLong("done",0),total=transfer.getLong("total",-1),now=android.os.SystemClock.elapsedRealtime();
            double speed=0;if(transferPreviousTime>0&&now>transferPreviousTime&&bytes>=transferPreviousBytes)speed=(bytes-transferPreviousBytes)*1000.0/(now-transferPreviousTime);transferPreviousBytes=bytes;transferPreviousTime=now;
            String amount=String.format(Locale.ROOT,"%.1f MB%s",bytes/1048576.0,total>=0?String.format(Locale.ROOT," / %.1f MB",total/1048576.0):" / unknown size");String extra="";
            if(state.equals("running")&&speed>0){extra=String.format(Locale.ROOT,"\n%.1f KB/s",speed/1024);if(total>bytes)extra+=String.format(Locale.ROOT," · ~%d sec remaining",(long)((total-bytes)/speed));}
            String error=transfer.getString("error","");details.setText((state.isEmpty()?"No transfers":state.toUpperCase(Locale.ROOT))+"\n"+amount+extra+(error.isEmpty()?"":"\n"+error)+"\nStorage: app-private downloads");bar.setIndeterminate(total<0&&state.equals("running"));if(total>0)bar.setProgress((int)Math.min(1000,bytes*1000.0/total));
            if(!state.equals(shown[0])){shown[0]=state;actions.removeAllViews();
                if(state.equals("running"))addButton(actions,"Pause",false,()->{transfer.edit().putString("state","paused").apply();androidx.work.WorkManager.getInstance(MainActivity.this).cancelUniqueWork(DownloadWorker.WORK);});
                if(state.equals("paused")||state.equals("failed"))addButton(actions,"Resume",true,()->{String originalUrl=transfer.getString("url","");transfer.edit().putString("state","running").remove("error").apply();DownloadWorker.enqueue(MainActivity.this,id,originalUrl);});
                if(state.equals("running")||state.equals("paused")||state.equals("failed"))addButton(actions,"Cancel download",false,()->{transfer.edit().putString("state","cancelled").apply();androidx.work.WorkManager.getInstance(MainActivity.this).cancelUniqueWork(DownloadWorker.WORK);DownloadWorker.partial(MainActivity.this,id).delete();});
                if(state.equals("complete"))addButton(actions,"Open downloaded video",true,()->openManagedDownload(id));
                if(state.equals("complete")&&prefs.getBoolean("auto_open_download",false)&&!transfer.getBoolean("opened",false)){transfer.edit().putBoolean("opened",true).apply();openManagedDownload(id);return;}
            }handler.postDelayed(this,1000);
        }};handler.post(transferRefresh);
    }
    private void openManagedDownload(String id) {
        File file=DownloadWorker.completed(this,id);if(!file.isFile()){toast("Downloaded file is unavailable.");return;}
        try{Uri uri=androidx.core.content.FileProvider.getUriForFile(this,getPackageName()+".files",file);autoStartNext=prefs.getBoolean("auto_play_download",false);open(uri,"Downloaded video");}catch(Exception e){toast("Cannot open downloaded video: "+e.getMessage());}
    }
    private OfflineTranslationService offlineTranslator() {return new OfflineTranslationService(prefs.getString("source_language","en"),prefs.getString("language","en"));}
    private void models() {
        title("On-device AI","Offline models","Download language models over Wi-Fi, then translate locally.");
        TextView resources=text("Measuring device resources…",12,MUTED);body.addView(resources);gap(body,14);final long[] previousCpu={android.os.Process.getElapsedCpuTime()},previousWall={android.os.SystemClock.elapsedRealtime()};
        modelStatsRefresh=new Runnable(){public void run(){if(!"Offline Models".equals(page))return;long now=android.os.SystemClock.elapsedRealtime(),cpu=android.os.Process.getElapsedCpuTime(),elapsed=now-previousWall[0];double usage=elapsed>0?100d*(cpu-previousCpu[0])/elapsed:0;previousWall[0]=now;previousCpu[0]=cpu;android.app.ActivityManager manager=(android.app.ActivityManager)getSystemService(ACTIVITY_SERVICE);android.app.ActivityManager.MemoryInfo memory=new android.app.ActivityManager.MemoryInfo();manager.getMemoryInfo(memory);android.os.Debug.MemoryInfo[] process=manager.getProcessMemoryInfo(new int[]{android.os.Process.myPid()});long appKb=process.length>0?process[0].getTotalPss():0;resources.setText(String.format(Locale.ROOT,"App CPU: %.0f%% of one core · App RAM: %.0f MB\nAvailable RAM: %.0f MB · Storage: %.1f GB",usage,appKb/1024.0,memory.availMem/1048576.0,getFilesDir().getUsableSpace()/1073741824.0));handler.postDelayed(this,2000);}};handler.postDelayed(modelStatsRefresh,500);

        LinearLayout c=card(body); label(c,"ON-DEVICE TRANSLATION",11,ACCENT); gap(c,8);
        label(c,"Google ML Kit language models",18,TEXT); gap(c,8);
        label(c,"Set source and target language tags in Settings. Model download requires Wi-Fi and contacts Google. Translation uses installed models on this device.",13,MUTED); gap(c,10);
        TextView status=text("Source: "+prefs.getString("source_language","en")+" · Target: "+prefs.getString("language","en"),13,MUTED);c.addView(status);
        addButton(c,"Download models for selected languages",true,()->{
            final OfflineTranslationService service; try{service=offlineTranslator();}catch(Exception e){toast(e.getMessage());return;}
            status.setText("Downloading required models over Wi-Fi…");
            service.downloadModels().addOnSuccessListener(v->{service.close();status.setText("Language models are installed. Translation can run offline.");}).addOnFailureListener(e->{service.close();status.setText("Model download failed: "+e.getMessage());});
        });
        addButton(c,"List or remove installed translation models",false,()->{
            status.setText("Checking installed models…"); OfflineTranslationService.installed().addOnSuccessListener(models->{
                if(models.isEmpty()){status.setText("No translation models installed.");return;}
                java.util.List<com.google.mlkit.nl.translate.TranslateRemoteModel> list=new java.util.ArrayList<>(models);
                String[] names=new String[list.size()];for(int i=0;i<list.size();i++)names[i]=list.get(i).getLanguage();
                status.setText("Select a model to remove it from this device.");
                new AlertDialog.Builder(this).setTitle("Remove installed model").setItems(names,(d,n)->new AlertDialog.Builder(this).setMessage("Remove "+names[n]+" model?").setNegativeButton("Cancel",null).setPositiveButton("Remove",(d2,w)->OfflineTranslationService.remove(list.get(n)).addOnSuccessListener(v->status.setText("Removed "+names[n])).addOnFailureListener(e->status.setText("Could not remove model: "+e.getMessage()))).show()).setNegativeButton("Cancel",null).show();
            }).addOnFailureListener(e->status.setText("Could not list models: "+e.getMessage()));
        });
        gap(body,16);LinearLayout other=card(body);label(other,"OFFLINE SPEECH RECOGNITION",11,ACCENT);gap(other,8);label(other,"Vosk speech model",18,TEXT);gap(other,8);
        File model=VoskModelManager.installed(this); label(other,String.format(Locale.ROOT,"Available storage: %.1f GB",getFilesDir().getUsableSpace()/1073741824.0),13,MUTED); gap(other,6); label(other,model.exists()?String.format(Locale.ROOT,"Installed · %.1f MB",VoskModelManager.size(model)/1048576.0):"No model installed.",14,MUTED); gap(other,6); label(other,"Download an authorized Vosk model ZIP for the video's spoken language, then import it. For example, small US English is about 40 MB compressed. Recognition runs entirely on this device.",13,MUTED);
        modelImportStatus=text(speechBusy?"A speech operation is running.":"",12,MUTED);gap(other,8);other.addView(modelImportStatus);
        addButton(other,"Open official Vosk model catalog",false,()->{try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("https://alphacephei.com/vosk/models")));}catch(Exception e){toast("No browser available.");}});
        gap(other,8);EditText checksum=input("Optional trusted SHA-256 checksum");checksum.setText(prefs.getString("vosk_sha256",""));other.addView(checksum,new LinearLayout.LayoutParams(-1,dp(48)));label(other,"If supplied, the full ZIP hash is checked before installation. Vosk also validates the extracted model.",12,MUTED);
        addButton(other,"Import downloaded Vosk model ZIP",true,()->{if(speechBusy){toast("A speech operation is running.");return;}String digest=checksum.getText().toString().trim();if(!digest.isEmpty()&&!digest.matches("(?i)[a-f0-9]{64}")){toast("Enter a 64-character SHA-256 or leave it blank.");return;}prefs.edit().putString("vosk_sha256",digest).apply();Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);i.setType("*/*");startActivityForResult(i,PICK_VOSK);});
        addButton(other,"Remove speech model",false,()->{if(speechBusy){toast("A speech operation is running.");return;}new AlertDialog.Builder(this).setMessage("Remove the installed speech model?").setNegativeButton("Cancel",null).setPositiveButton("Remove",(d,w)->{VoskModelManager.delete(model);show("Offline Models");}).show();});
    }
    private boolean cloudAllowed(){if(prefs.getBoolean("offline_only",false)){toast("Cloud AI is blocked by Offline-only settings.");return false;}return true;}
    private void chooseAutomaticMode(TextView status){
        String[] modes={"Offline · on-device transcription, translation and voice", "Hybrid · offline transcription and voice, NVIDIA translation", "Online · NVIDIA transcription, translation and voice"};
        new AlertDialog.Builder(this).setTitle("Choose dubbing mode").setItems(modes,(dialog,which)->{
            if(which==0){runOfflineDub(status);return;}
            new AlertDialog.Builder(this).setTitle("Send data to NVIDIA?").setMessage(which==1?"The transcript text will be sent to NVIDIA for translation. Your video and audio stay on this device. API requests may consume quota.":"Audio chunks and translated caption text will be sent to NVIDIA for processing. The video itself is not uploaded. API requests may consume quota.").setNegativeButton("Cancel",null).setPositiveButton("Continue",(d,w)->runCloudDub(which==2,status)).show();
        }).setNegativeButton("Cancel",null).show();
    }
    private void runCloudDub(boolean online,TextView status){
        if(!cloudAllowed())return;
        if(current==null||speechBusy||generating){toast("Open a video and wait for ongoing speech processing.");return;}
        final boolean transcribe=prefs.getBoolean("auto_transcribe",true),translate=prefs.getBoolean("auto_translate",true),speak=prefs.getBoolean("auto_voice",true);
        if(!transcribe&&!translate&&!speak){toast("Enable at least one automatic stage in Settings.");return;}
        if(transcribe&&!online&&!VoskModelManager.installed(this).isDirectory()){toast("Import a Vosk model in Offline Models first.");return;}
        final java.util.List<SubtitleService.Cue> existing=new java.util.ArrayList<>(cues);if(!transcribe&&existing.isEmpty()){toast("Import or generate captions first, or enable automatic transcription.");return;}
        final String api;try{api=secure.load();}catch(Exception e){toast("Cannot read NVIDIA key.");return;}if(api.isEmpty()){toast("Save your NVIDIA key in Settings first.");return;}
        final String model=prefs.getString("nvidia_model",""),from=prefs.getString("source_language","en"),to=prefs.getString("language","en");
        if(translate&&model.isEmpty()){toast("Select an NVIDIA chat model in Settings.");return;}if(online&&transcribe&&!from.contains("-")){toast("Set a full source language tag, e.g. en-US.");return;}if(online&&speak&&(prefs.getString("nvidia_voice","").isEmpty()||!to.contains("-"))){toast("Select an NVIDIA voice and full target language tag in Settings.");return;}
        final Uri input=current;final String key=input.toString();speechBusy=true;status.setText("Starting "+(online?"online":"hybrid")+" pipeline…");
        processing.execute(()->{try{
            java.util.List<SubtitleService.Cue> source;if(transcribe){final long[] last={0};VideoTranscriptionService.Progress progress=(position,duration)->{long now=android.os.SystemClock.elapsedRealtime();if(now-last[0]>700){last[0]=now;runOnUiThread(()->status.setText(String.format(Locale.ROOT,"Transcribing audio: %d:%02d",position/60000,(position/1000)%60)));}};source=online?TranscriptionCache.get(getApplicationContext(),input,"nvidia-parakeet:"+from,()->AutoDubbingService.transcribeNvidia(getApplicationContext(),input,api,from,progress)):TranscriptionCache.get(getApplicationContext(),input,TranscriptionCache.voskVersion(getApplicationContext()),()->VideoTranscriptionService.transcribe(getApplicationContext(),input,progress));prefs.edit().putString("original_subtitle:"+key,SubtitleService.format(source)).apply();}else source=existing;
            java.util.List<SubtitleService.Cue> result=new java.util.ArrayList<>();if(translate){NvidiaApiService service=new NvidiaApiService(api);int i=0;for(SubtitleService.Cue cue:source){if(Thread.currentThread().isInterrupted())throw new InterruptedException("Cancelled");String cache="translation:"+hash(model+"\n"+to+"\n"+cue.text);String text=prefs.getString(cache,null);if(text==null){text=service.translate(model,to,cue.text).text;prefs.edit().putString(cache,text).apply();}result.add(new SubtitleService.Cue(cue.start,cue.end,text));int progress=++i;runOnUiThread(()->status.setText("NVIDIA translation "+progress+" / "+source.size()));}}else result.addAll(source);
            if(speak)SubtitleService.validateDub(result,online?1500:TextToSpeech.getMaxSpeechInputLength());prefs.edit().putString("subtitle:"+key,SubtitleService.format(result)).apply();
            runOnUiThread(()->{speechBusy=false;if(current==null||!key.equals(current.toString())||!"Dub Video".equals(page)){status.setText("Captions saved. Reopen the video to generate speech.");return;}if(transcribe)originalCues=new java.util.ArrayList<>(source);cues=result;if(!speak)status.setText("Processing complete; voice generation disabled.");else if(online)generateNvidiaDub(key,status);else generateTimedDub(key,status);});
        }catch(Exception e){runOnUiThread(()->{speechBusy=false;status.setText("Dubbing stopped: "+e.getMessage());});}});
    }
    /** Explicitly offline: Vosk, downloaded ML Kit models, and an installed Android TTS voice. */
    private void runOfflineDub(TextView status) {
        if(current==null||speechBusy||generating){toast("Open a video and wait for ongoing speech processing.");return;}
        final boolean transcribe=prefs.getBoolean("auto_transcribe",true),translate=prefs.getBoolean("auto_translate",true),speak=prefs.getBoolean("auto_voice",true);
        if(!transcribe&&!translate&&!speak){toast("Enable at least one automatic stage in Settings.");return;}
        if(transcribe&&!VoskModelManager.installed(this).isDirectory()){toast("Import a Vosk model in Offline Models first.");return;}
        final java.util.List<SubtitleService.Cue> existing=new java.util.ArrayList<>(cues);if(!transcribe&&existing.isEmpty()){toast("Import or generate captions first, or enable automatic transcription.");return;}
        final Uri input=current;final String key=input.toString(),from=prefs.getString("source_language","en"),to=prefs.getString("language","en");speechBusy=true;
        status.setText("Starting offline pipeline…");
        processing.execute(()->{OfflineTranslationService translator=null;try{
            java.util.List<SubtitleService.Cue> source;
            if(transcribe){final long[] last={0};source=TranscriptionCache.get(getApplicationContext(),input,TranscriptionCache.voskVersion(getApplicationContext()),()->VideoTranscriptionService.transcribe(getApplicationContext(),input,(position,duration)->{long now=android.os.SystemClock.elapsedRealtime();if(now-last[0]>700){last[0]=now;runOnUiThread(()->status.setText(String.format(Locale.ROOT,"Offline transcription: %d:%02d",position/60000,(position/1000)%60)));}}));}else source=existing;
            String sourceSrt=SubtitleService.format(source);if(transcribe)prefs.edit().putString("original_subtitle:"+key,sourceSrt).apply();
            java.util.List<SubtitleService.Cue> result=new java.util.ArrayList<>();
            if(translate&&!Locale.forLanguageTag(from).getLanguage().equals(Locale.forLanguageTag(to).getLanguage())) {
                translator=new OfflineTranslationService(from,to);
                int i=0;for(SubtitleService.Cue cue:source){if(Thread.currentThread().isInterrupted())throw new InterruptedException("Cancelled");String cache="offline-translation:"+hash(from+"\n"+to+"\n"+cue.text);String text=prefs.getString(cache,null);if(text==null){text=com.google.android.gms.tasks.Tasks.await(translator.translate(cue.text));prefs.edit().putString(cache,text).apply();}result.add(new SubtitleService.Cue(cue.start,cue.end,text));int progress=++i;runOnUiThread(()->status.setText("Offline translation "+progress+" / "+source.size()));}
            }else result.addAll(source);
            if(speak)SubtitleService.validateDub(result,android.speech.tts.TextToSpeech.getMaxSpeechInputLength());
            prefs.edit().putString("subtitle:"+key,SubtitleService.format(result)).apply();
            runOnUiThread(()->{speechBusy=false;if(current==null||!key.equals(current.toString())||!"Dub Video".equals(page)){status.setText("Offline captions saved. Reopen the video to generate speech.");return;}if(transcribe)originalCues=new java.util.ArrayList<>(source);cues=result;if(speak)generateTimedDub(key,status);else status.setText("Offline processing complete. Captions saved; voice generation is disabled.");});
        }catch(Exception e){runOnUiThread(()->{speechBusy=false;status.setText("Offline pipeline stopped: "+e.getMessage()+". Check installed models and language settings.");});}finally{if(translator!=null)translator.close();}});
    }
    private void transcribeNvidia(TextView status) {
        if(!cloudAllowed())return;
        if(current==null||speechBusy){toast("Open a video and wait for any speech operation to finish.");return;}
        final String api;try{api=secure.load();}catch(Exception e){toast("Cannot read NVIDIA key.");return;}if(api.isEmpty()){toast("Save your NVIDIA key in Settings first.");return;}
        final String language=prefs.getString("source_language","en");if(!language.contains("-")){toast("Set a full source language tag, for example en-US, in Settings.");return;}
        final Uri input=current;final String key=input.toString();speechBusy=true;status.setText("Preparing audio chunks for NVIDIA…");
        processing.execute(()->{try{java.util.List<SubtitleService.Cue> result=TranscriptionCache.get(getApplicationContext(),input,"nvidia-parakeet:"+language,()->AutoDubbingService.transcribeNvidia(getApplicationContext(),input,api,language,(position,duration)->runOnUiThread(()->status.setText(String.format(Locale.ROOT,"NVIDIA audio processed: %d:%02d",position/60000,(position/1000)%60)))));
            if(result.isEmpty())throw new java.io.IOException("No speech returned. Check source language and model availability.");String srt=SubtitleService.format(result);StringBuilder text=new StringBuilder();for(SubtitleService.Cue cue:result){if(text.length()>0)text.append(' ');text.append(cue.text);}
            prefs.edit().putString("subtitle:"+key,srt).putString("original_subtitle:"+key,srt).putString("original:"+key,text.toString()).apply();runOnUiThread(()->{speechBusy=false;if(current!=null&&key.equals(current.toString())){cues=result;originalCues=new java.util.ArrayList<>(result);}status.setText("NVIDIA transcription complete. Timings are approximate 12-second chunks; review and edit captions.");});
        }catch(Exception e){runOnUiThread(()->{speechBusy=false;status.setText("NVIDIA transcription failed: "+e.getMessage());});}});
    }
    private void transcribeVideo(TextView status) {
        if(current==null){toast("Open a video first.");return;}if(speechBusy){toast("Another speech operation is running.");return;}
        if(!VoskModelManager.installed(this).isDirectory()){toast("Import a Vosk speech model in Offline Models first.");return;}
        final Uri input=current; final String key=input.toString(); speechBusy=true;status.setText("Loading offline speech model…");
        processing.execute(()->{try {
            final long[] last={0}; java.util.List<SubtitleService.Cue> result=TranscriptionCache.get(getApplicationContext(),input,TranscriptionCache.voskVersion(getApplicationContext()),()->VideoTranscriptionService.transcribe(getApplicationContext(),input,(position,duration)->{long now=android.os.SystemClock.elapsedRealtime();if(now-last[0]<500)return;last[0]=now;runOnUiThread(()->status.setText(String.format(Locale.ROOT,"Transcribing audio: %d:%02d%s",position/60000,(position/1000)%60,duration>0?String.format(Locale.ROOT," / %d:%02d",duration/60000,(duration/1000)%60):"")));}));
            String srt=SubtitleService.format(result);StringBuilder text=new StringBuilder();for(SubtitleService.Cue cue:result){if(text.length()>0)text.append(' ');text.append(cue.text);}
            prefs.edit().putString("subtitle:"+key,srt).putString("original_subtitle:"+key,srt).putString("original:"+key,text.toString()).apply();
            runOnUiThread(()->{speechBusy=false;if(current!=null&&key.equals(current.toString())){cues=result;originalCues=new java.util.ArrayList<>(result);}status.setText("Transcription complete: "+result.size()+" timed cues. Review accuracy before translation.");});
        }catch(Exception e){runOnUiThread(()->{speechBusy=false;status.setText("Offline transcription failed: "+e.getMessage());});}});
    }
    private void offlineNotes(EditText original,EditText translated,TextView status) {
        String content=original.getText().toString().trim(); if(content.isEmpty()){toast("Enter original text first.");return;}
        final OfflineTranslationService service;try{service=offlineTranslator();}catch(Exception e){toast(e.getMessage());return;}
        status.setText("Translating on device…");service.translate(content).addOnSuccessListener(text->{service.close();translated.setText(text);status.setText("Translated locally. Save notes to keep edits.");}).addOnFailureListener(e->{service.close();status.setText("Offline translation failed. Download both language models in Offline Models first: "+e.getMessage());});
    }
    private void offlineCaptions(TextView status) {
        if(current==null||cues.isEmpty()){toast("Import SRT or VTT captions first.");return;}
        final OfflineTranslationService service;try{service=offlineTranslator();}catch(Exception e){toast(e.getMessage());return;}
        String key=current.toString(); java.util.List<SubtitleService.Cue> source=new java.util.ArrayList<>(cues), output=new java.util.ArrayList<>();
        class Job {int index=0; void next(){
            if(index==source.size()){service.close();String sub=SubtitleService.format(output);prefs.edit().putString("subtitle:"+key,sub).apply();if(current!=null&&key.equals(current.toString()))cues=output;status.setText("Offline caption translation complete. Review it before dubbing.");return;}
            SubtitleService.Cue cue=source.get(index);status.setText("Translating locally "+(index+1)+" / "+source.size());
            service.translate(cue.text).addOnSuccessListener(text->{output.add(new SubtitleService.Cue(cue.start,cue.end,text));index++;next();}).addOnFailureListener(e->{service.close();status.setText("Offline translation failed. Download language models first: "+e.getMessage());});
        }} new Job().next();
    }
    private static String hash(String value) {
        try { byte[] bytes=MessageDigest.getInstance("SHA-256").digest(value.getBytes("UTF-8")); StringBuilder b=new StringBuilder(); for(byte x:bytes)b.append(String.format(Locale.ROOT,"%02x",x & 255)); return b.toString(); } catch(Exception e){throw new IllegalStateException(e);}
    }
    private File dubFile(String key) { return new File(getFilesDir(),"dub-"+hash(key)+".wav"); }
    private void releaseBackground(){if(background!=null){try{background.release();}catch(Exception ignored){}background=null;}}
    private void loadBackground(){releaseBackground();if(current==null||!prefs.getBoolean("background_enabled:"+current,false))return;String uri=prefs.getString("background:"+current,"");if(uri.isEmpty()){toast("Import a background track first.");return;}try{background=new MediaPlayer();background.setDataSource(this,Uri.parse(uri));background.prepare();}catch(Exception e){releaseBackground();toast("Unable to open background audio.");}}
    private void releaseDub() { if(timedDub!=null){timedDub.release();timedDub=null;} if(dub!=null) { try {dub.release();} catch(Exception ignored) {} dub=null; } }
    private void loadDub() {
        releaseDub(); if(current==null || !prefs.getBoolean("dub:"+current,false)) return;
        String k=current.toString(); String dir=prefs.getString("timed_dir:"+k,""); String manifest=prefs.getString("timed_manifest:"+k,"");
        if(!dir.isEmpty() && !manifest.isEmpty()){try {timedDub=new TimedDubPlayer(new File(getFilesDir(),dir),manifest);return;}catch(Exception e){toast("Timed dub is unavailable.");}}
        File file=dubFile(current.toString()); if(!file.isFile()){toast("Generate a speech track first."); return;}
        try { dub=new MediaPlayer(); dub.setDataSource(file.getAbsolutePath()); dub.prepare(); } catch(Exception e) { releaseDub(); toast("Cannot play generated speech track."); }
    }
    private void discoverModels(TextView status) {
        if(!cloudAllowed())return;
        final String apiKey; try {apiKey=secure.load();} catch(Exception e){toast("Unable to read the stored key. Save it again.");return;}
        if(apiKey.isEmpty()){toast("Save an NVIDIA API key first.");return;} status.setText("Loading NVIDIA model catalog…");
        network.execute(()->{try {List<String> models=new NvidiaApiService(apiKey).models(); runOnUiThread(()->{
            if(isFinishing()||isDestroyed())return;
            if(models.isEmpty()){status.setText("No models returned for this account.");return;}
            String selected=prefs.getString("nvidia_model","");if(selected.isEmpty()||!models.contains(selected)){selected=NvidiaApiService.suggestChatModel(models);if(!selected.isEmpty())prefs.edit().putString("nvidia_model",selected).apply();}
            status.setText((selected.isEmpty()?"Choose a chat model.":"Suggested: "+selected+". ")+"Catalog membership does not guarantee access or chat support.");
            new AlertDialog.Builder(this).setTitle("Choose a chat-capable model").setItems(models.toArray(new String[0]),(dialog,which)->{String choice=models.get(which);prefs.edit().putString("nvidia_model",choice).apply();status.setText("Selected model: "+choice);}).setNegativeButton("Cancel",null).show();
        });}catch(Exception e){runOnUiThread(()->status.setText("Model discovery failed: "+e.getMessage()));}});
    }
    private void translate(EditText original,EditText translated,TextView status,String key) {
        if(!cloudAllowed())return;
        String source=original.getText().toString().trim(), lang=prefs.getString("language","en"), model=prefs.getString("nvidia_model","");
        if(source.isEmpty()){toast("Enter the original transcript first.");return;} if(source.length()>12000){toast("Translate up to 12,000 characters at a time.");return;}
        if(model.isEmpty()){toast("Discover and select an NVIDIA chat model in Settings first.");return;}
        final String apiKey; try{apiKey=secure.load();}catch(Exception e){toast("Unable to read the stored key.");return;} if(apiKey.isEmpty()){toast("Save your NVIDIA API key in Settings.");return;}
        String cache="translation:"+hash(model+"\n"+lang+"\n"+source); String cached=prefs.getString(cache,null);
        if(cached!=null){translated.setText(cached);status.setText("Loaded cached translation; no API request made.");return;}
        status.setText("Translating with NVIDIA…"); network.execute(()->{try {NvidiaApiService.Result result=new NvidiaApiService(apiKey).translate(model,lang,source);prefs.edit().putString(cache,result.text).apply(); runOnUiThread(()->{if(!isFinishing()&&!isDestroyed()){translated.setText(result.text);status.setText("Translated in "+result.millis+" ms · usage: "+result.usage+". Save notes to keep edits.");}});}catch(Exception e){runOnUiThread(()->status.setText("Translation failed: "+e.getMessage()));}});
    }
    private Voice offlineVoice(Locale locale){
        if(!ttsReady||tts.getVoices()==null)return null;String preferred=prefs.getString("offline_voice","");Voice fallback=null;
        for(Voice v:tts.getVoices())if(!v.isNetworkConnectionRequired()&&v.getLocale()!=null&&v.getLocale().getLanguage().equals(locale.getLanguage())&&(v.getFeatures()==null||!v.getFeatures().contains("notInstalled"))){if(v.getName().equals(preferred))return v;if(fallback==null||v.getLocale().equals(locale))fallback=v;}return fallback;
    }
    private void selectOfflineVoice(){
        if(!ttsReady||tts.getVoices()==null){toast("Text-to-speech is not ready.");return;}Locale target=Locale.forLanguageTag(prefs.getString("language","en"));java.util.List<String> names=new java.util.ArrayList<>();for(Voice v:tts.getVoices())if(!v.isNetworkConnectionRequired()&&v.getLocale()!=null&&v.getLocale().getLanguage().equals(target.getLanguage())&&(v.getFeatures()==null||!v.getFeatures().contains("notInstalled")))names.add(v.getName());java.util.Collections.sort(names);names.add(0,"Automatic");
        new AlertDialog.Builder(this).setTitle("Offline voice · "+target.toLanguageTag()).setItems(names.toArray(new String[0]),(d,n)->{prefs.edit().putString("offline_voice",n==0?"":names.get(n)).apply();toast(n==0?"Automatic voice selected.":"Offline voice selected.");}).setNegativeButton("Cancel",null).show();
    }
    private void generateDub(String content,String key,TextView status) {
        if(generating){toast("Speech generation is already running.");return;} if(!ttsReady){toast("Android text-to-speech is not ready.");return;} content=content.trim(); if(content.isEmpty()){toast("Enter translated text first.");return;} if(content.length()>TextToSpeech.getMaxSpeechInputLength()){toast("Text is too long for the installed speech engine; shorten it.");return;}
        Locale locale=Locale.forLanguageTag(prefs.getString("language","en")); Voice chosen=offlineVoice(locale);
        if(chosen==null){toast("No installed offline voice for this language. Install voice data in Android settings.");return;}
        if(tts.setVoice(chosen)!=TextToSpeech.SUCCESS){toast("Could not select the offline voice.");return;} tts.setSpeechRate(prefs.getFloat("tts_rate",1f));
        final File output=dubFile(key), temp=new File(getCacheDir(),"speech-"+System.nanoTime()+".wav"); final String id="dub-"+System.nanoTime(); generating=true; status.setText("Generating with offline voice "+chosen.getName()+"…");
        tts.setOnUtteranceProgressListener(new UtteranceProgressListener(){public void onStart(String utteranceId){} public void onError(String utteranceId){finish(utteranceId,false);} public void onDone(String utteranceId){finish(utteranceId,true);} private void finish(String utteranceId,boolean ok){if(!id.equals(utteranceId))return; runOnUiThread(()->{generating=false; if(ok && temp.isFile() && temp.length()>44){releaseDub(); if(temp.renameTo(output)){deleteTimedDub(key); prefs.edit().putBoolean("dub:"+key,true).apply();status.setText("Speech track saved. Enable the track toggle to play it."); if(current!=null&&key.equals(current.toString())){if(dubToggle!=null)dubToggle.setChecked(true);loadDub();}}else{temp.delete();status.setText("Could not save generated track.");}} else {temp.delete();status.setText("Speech generation failed in the installed engine.");}});}});
        if(tts.synthesizeToFile(content,null,temp,id)!=TextToSpeech.SUCCESS){generating=false;temp.delete();status.setText("Speech engine rejected the request.");}
    }
    private void deleteTimedDub(String key) {
        String dir=prefs.getString("timed_dir:"+key,"");
        prefs.edit().remove("timed_dir:"+key).remove("timed_manifest:"+key).apply();
        if(dir.startsWith("timed-") && !dir.contains("/")) removeDirectory(new File(getFilesDir(),dir));
    }
    private static void removeDirectory(File dir) {File[] files=dir.listFiles(); if(files!=null)for(File f:files)if(f.isFile())f.delete(); dir.delete();}
    private void translateCaptions(TextView status) {
        if(!cloudAllowed())return;
        if(current==null || cues.isEmpty()){toast("Import SRT or VTT captions first.");return;}
        final String apiKey; try{apiKey=secure.load();}catch(Exception e){toast("Unable to read stored key.");return;}
        String model=prefs.getString("nvidia_model",""),lang=prefs.getString("language","en"), key=current.toString();
        if(apiKey.isEmpty()||model.isEmpty()){toast("Save an NVIDIA key and select a model in Settings.");return;}
        java.util.List<SubtitleService.Cue> source=new java.util.ArrayList<>(cues);
        if(source.size()>500){toast("At most 500 captions per translation.");return;}
        status.setText("Translating 0 / "+source.size()+" cues…");
        network.execute(()->{try {java.util.List<SubtitleService.Cue> result=new java.util.ArrayList<>(); NvidiaApiService client=new NvidiaApiService(apiKey); int i=0;
            for(SubtitleService.Cue c:source) {
                if(Thread.currentThread().isInterrupted())return;
                String cache="translation:"+hash(model+"\n"+lang+"\n"+c.text); String translated=prefs.getString(cache,null);
                if(translated==null){translated=client.translate(model,lang,c.text).text; prefs.edit().putString(cache,translated).apply();}
                result.add(new SubtitleService.Cue(c.start,c.end,translated)); final int progress=++i; runOnUiThread(()->status.setText("Translated "+progress+" / "+source.size()+" cues"));
            }
            String sub=SubtitleService.format(result); prefs.edit().putString("subtitle:"+key,sub).apply();
            runOnUiThread(()->{if(current!=null && current.toString().equals(key))cues=result;status.setText("Caption translation complete. Review before generating speech.");});
        } catch(Exception e){runOnUiThread(()->status.setText("Translation stopped: "+e.getMessage()+". Original captions retained."));}});
    }
    private void discoverNvidiaVoices(TextView status) {
        if(!cloudAllowed())return;
        final String key;try{key=secure.load();}catch(Exception e){toast("Could not read API key.");return;}if(key.isEmpty()){toast("Save your NVIDIA API key first.");return;}
        status.setText("Discovering Magpie voices…");network.execute(()->{try{java.util.List<String> voices=new NvidiaSpeechService(key).voices();runOnUiThread(()->{if(isFinishing()||isDestroyed())return;if(voices.isEmpty()){status.setText("No voices returned by NVIDIA.");return;}status.setText("Choose a voice matching your target language.");new AlertDialog.Builder(this).setTitle("NVIDIA speech voice").setItems(voices.toArray(new String[0]),(d,n)->{prefs.edit().putString("nvidia_voice",voices.get(n)).apply();status.setText("Speech voice: "+voices.get(n));}).setNegativeButton("Cancel",null).show();});}catch(Exception e){runOnUiThread(()->status.setText("Voice discovery failed: "+e.getMessage()));}});
    }
    private void generateNvidiaDub(String key,TextView status) {
        if(!cloudAllowed())return;
        if(generating){toast("Speech generation is already running.");return;} final java.util.List<SubtitleService.Cue> source=new java.util.ArrayList<>(cues);
        try{SubtitleService.validateDub(source,1500);}catch(Exception e){toast(e.getMessage());return;}
        final String api;try{api=secure.load();}catch(Exception e){toast("Cannot read API key.");return;}String voice=prefs.getString("nvidia_voice",""),lang=prefs.getString("language","en");
        if(api.isEmpty()||voice.isEmpty()){toast("Save an NVIDIA key and discover a speech voice in Settings first.");return;}
        if(!lang.contains("-")){toast("Set a full target language tag, for example en-US, in Settings.");return;}
        String dirname="timed-"+hash(key)+"-"+System.nanoTime();File dir=new File(getFilesDir(),dirname);if(!dir.mkdir()){toast("Cannot create speech directory.");return;}generating=true;status.setText("Generating NVIDIA speech 0 / "+source.size());
        network.execute(()->{try{NvidiaSpeechService service=new NvidiaSpeechService(api);JSONArray manifest=new JSONArray();long started=System.nanoTime();int count=0;
            for(SubtitleService.Cue cue:source){if(Thread.currentThread().isInterrupted())throw new InterruptedException("Cancelled");service.synthesize(cue.text,lang,voice,new File(dir,count+".wav"));manifest.put(new JSONObject().put("start",cue.start).put("end",cue.end));int progress=++count;runOnUiThread(()->status.setText("NVIDIA speech "+progress+" / "+source.size()+" cues"));}
            runOnUiThread(()->{generating=false;releaseDub();deleteTimedDub(key);prefs.edit().putString("timed_dir:"+key,dirname).putString("timed_manifest:"+key,manifest.toString()).putBoolean("dub:"+key,true).apply();status.setText("NVIDIA speech complete in "+((System.nanoTime()-started)/1000000)+" ms · "+source.size()+" requests.");if(current!=null&&key.equals(current.toString())){if(dubToggle!=null)dubToggle.setChecked(true);loadDub();}});
        }catch(Exception e){removeDirectory(dir);runOnUiThread(()->{generating=false;status.setText("NVIDIA speech failed: "+e.getMessage());});}});
    }
    private void generateTimedDub(String key,TextView status) {
        if(generating){toast("Speech generation is already running.");return;} if(!ttsReady){toast("Android text-to-speech is not ready.");return;}
        final java.util.List<SubtitleService.Cue> source=new java.util.ArrayList<>(cues);
        try{SubtitleService.validateDub(source,TextToSpeech.getMaxSpeechInputLength());}catch(IllegalArgumentException e){toast(e.getMessage());return;}
        Locale locale=Locale.forLanguageTag(prefs.getString("language","en")); Voice selected=offlineVoice(locale);
        if(selected==null || tts.setVoice(selected)!=TextToSpeech.SUCCESS){toast("Install an offline voice for this language in Android settings.");return;} tts.setSpeechRate(prefs.getFloat("tts_rate",1f));
        String dirname="timed-"+hash(key)+"-"+System.nanoTime(); File dir=new File(getFilesDir(),dirname); if(!dir.mkdir()){toast("Cannot create speech directory.");return;}
        generating=true; JSONArray manifest=new JSONArray(); String prefix="cue-"+System.nanoTime()+"-";
        class Job extends UtteranceProgressListener {
            int index=0; boolean ended=false;
            void fail(String msg){if(ended)return;ended=true;generating=false;removeDirectory(dir);status.setText(msg);}
            void next(){
                if(ended)return;
                if(index==source.size()) {ended=true; generating=false; releaseDub(); deleteTimedDub(key); prefs.edit().putString("timed_dir:"+key,dirname).putString("timed_manifest:"+key,manifest.toString()).putBoolean("dub:"+key,true).apply(); status.setText("Timed dub ready: "+index+" cues. Enable the speech track toggle.");if(current!=null && key.equals(current.toString())){if(dubToggle!=null)dubToggle.setChecked(true);loadDub();}return;}
                SubtitleService.Cue cue=source.get(index); status.setText("Generating offline speech "+(index+1)+" / "+source.size());
                File out=new File(dir,index+".wav"); if(tts.synthesizeToFile(cue.text,null,out,prefix+index)!=TextToSpeech.SUCCESS)fail("Speech engine rejected cue "+(index+1));
            }
            public void onStart(String id){} public void onError(String id){if(id.startsWith(prefix))runOnUiThread(()->fail("Speech generation failed at cue "+(index+1)));}
            public void onDone(String id){if(!id.startsWith(prefix))return;runOnUiThread(()->{if(ended||!id.equals(prefix+index))return;File f=new File(dir,index+".wav");if(!f.isFile()||f.length()<=44){fail("Speech engine produced an empty cue.");return;}try{SubtitleService.Cue c=source.get(index);manifest.put(new JSONObject().put("start",c.start).put("end",c.end));index++;next();}catch(Exception e){fail("Could not save timed dub.");}});}
        }
        Job job=new Job();tts.setOnUtteranceProgressListener(job);job.next();
    }
    private void settings() {
        title("Preferences","Make it yours","Playback and text-to-speech preferences are saved on this device.");
        LinearLayout c=card(body); label(c,"PLAYBACK",11,ACCENT); gap(c,8); Switch audio=new Switch(this); audio.setText("Original audio"); audio.setTextColor(TEXT); audio.setChecked(prefs.getBoolean("audio",true)); audio.setOnCheckedChangeListener((b,checked)->prefs.edit().putBoolean("audio",checked).apply()); c.addView(audio); gap(c,14); label(c,"Playback speed",14,TEXT); Spinner speed=new Spinner(this); String[] speeds={"0.75×","1.0×","1.25×","1.5×","2.0×"}; float[] values={.75f,1f,1.25f,1.5f,2f}; ArrayAdapter<String> sa=new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,speeds); speed.setAdapter(sa); int selected=1; for(int i=0;i<values.length;i++)if(values[i]==prefs.getFloat("speed",1f))selected=i; speed.setSelection(selected); speed.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){ public void onItemSelected(android.widget.AdapterView<?> p,View v,int pos,long id){prefs.edit().putFloat("speed",values[pos]).apply();} public void onNothingSelected(android.widget.AdapterView<?> p){} }); c.addView(speed); gap(c,8); label(c,"Changes apply the next time a video is opened.",12,MUTED);
        gap(body,16);LinearLayout stages=card(body);label(stages,"AUTOMATIC OFFLINE PIPELINE",11,ACCENT);gap(stages,8);label(stages,"Select independent stages for Start automatic offline dub. No cloud AI calls are made.",13,MUTED);gap(stages,8);
        for(String[] item:new String[][]{{"auto_transcribe","Transcribe video", "true"},{"auto_translate","Translate captions on device","true"},{"auto_voice","Generate offline speech", "true"}}){Switch toggle=new Switch(this);toggle.setText(item[1]);toggle.setTextColor(TEXT);toggle.setChecked(prefs.getBoolean(item[0],Boolean.parseBoolean(item[2])));toggle.setOnCheckedChangeListener((button,checked)->prefs.edit().putBoolean(item[0],checked).apply());stages.addView(toggle);}
        Switch offlineOnly=new Switch(this);offlineOnly.setText("Block new cloud AI requests (offline-only)");offlineOnly.setTextColor(TEXT);offlineOnly.setChecked(prefs.getBoolean("offline_only",false));offlineOnly.setOnCheckedChangeListener((b,checked)->prefs.edit().putBoolean("offline_only",checked).apply());gap(stages,10);stages.addView(offlineOnly);label(stages,"Does not cancel a request already in progress. Explicit model downloads still use the network.",12,MUTED);
        gap(body,16); LinearLayout ai=card(body); label(ai,"NVIDIA AI TRANSLATION",11,ACCENT); gap(ai,8); label(ai,"API credential",15,TEXT); gap(ai,6);
        label(ai,"Your key is encrypted with Android Keystore. Translation sends transcript text to NVIDIA and may consume your quota. Models and prices depend on your account.",13,MUTED); gap(ai,10);
        EditText apiKey=input("Paste NVIDIA API key"); apiKey.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD); ai.addView(apiKey,new LinearLayout.LayoutParams(-1,dp(48)));
        TextView modelStatus=text("Selected model: "+prefs.getString("nvidia_model","none"),12,MUTED); gap(ai,10); ai.addView(modelStatus);
        addButton(ai,"Save API key",true,()->{String value=apiKey.getText().toString().trim(); if(value.isEmpty()){toast("Enter an API key.");return;} try {secure.save(value);apiKey.setText("");toast("Key stored securely on this device.");}catch(Exception e){toast("Unable to store key securely on this device.");}});
        addButton(ai,"Discover and select NVIDIA model",false,()->discoverModels(modelStatus));
        addButton(ai,"Discover NVIDIA speech voices",false,()->discoverNvidiaVoices(modelStatus));
        addButton(ai,"Remove API key",false,()->{secure.clear();toast("API key removed.");});
        gap(body,16); LinearLayout sourceCard=card(body); label(sourceCard,"SOURCE LANGUAGE",11,ACCENT); gap(sourceCard,8); label(sourceCard,"Language tag for on-device translation, such as en, hi or es.",13,MUTED); gap(sourceCard,8); EditText sourceLang=input("en"); sourceLang.setText(prefs.getString("source_language","en")); sourceCard.addView(sourceLang,new LinearLayout.LayoutParams(-1,dp(48))); addButton(sourceCard,"Save source language",false,()->{String v=sourceLang.getText().toString().trim();if(v.isEmpty()||Locale.forLanguageTag(v).getLanguage().isEmpty()){toast("Enter a valid language tag.");return;}prefs.edit().putString("source_language",v).apply();toast("Source language saved.");});
        gap(body,16); LinearLayout voice=card(body); label(voice,"TARGET LANGUAGE AND TEXT-TO-SPEECH",11,ACCENT); gap(voice,8); label(voice,"Language tag",15,TEXT); gap(voice,7); label(voice,"For example en, hi, ml or es. Voice data must be installed in Android settings.",13,MUTED); gap(voice,9); EditText lang=input("en"); lang.setText(prefs.getString("language","en")); voice.addView(lang,new LinearLayout.LayoutParams(-1,dp(48))); addButton(voice,"Save language",false,()->{ String value=lang.getText().toString().trim(); if(value.isEmpty()||Locale.forLanguageTag(value).getLanguage().isEmpty()) { toast("Enter a valid language tag."); return; } prefs.edit().putString("language",value).apply(); toast("Language saved."); }); addButton(voice,"Android voice settings",false,()->{ try { startActivity(new Intent("com.android.settings.TTS_SETTINGS")); } catch(Exception e) { toast("Open text-to-speech settings on your device."); } }); addButton(voice,"Select installed offline voice",false,this::selectOfflineVoice);gap(voice,10);label(voice,"Speech generation speed",13,TEXT);Spinner speechRate=new Spinner(this);String[] rateLabels={"0.75×","1.0×","1.25×","1.5×"};float[] rateValues={.75f,1f,1.25f,1.5f};speechRate.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,rateLabels));int selectedRate=1;for(int i=0;i<rateValues.length;i++)if(rateValues[i]==prefs.getFloat("tts_rate",1f))selectedRate=i;speechRate.setSelection(selectedRate);speechRate.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){public void onItemSelected(android.widget.AdapterView<?> p,View v,int pos,long id){prefs.edit().putFloat("tts_rate",rateValues[pos]).apply();}public void onNothingSelected(android.widget.AdapterView<?> p){}});voice.addView(speechRate);
    }
    @Override protected void onPause() { if(youtubePlayer!=null)youtubePlayer.onPause(); savePosition(); if(!pipStarting && !isInPictureInPictureMode()){if(video!=null && video.isPlaying()) video.pause(); if(dub!=null && dub.isPlaying()) dub.pause(); if(background!=null && background.isPlaying()) background.pause(); if(timedDub!=null) timedDub.release();} super.onPause(); }
    @Override protected void onResume(){super.onResume();if(youtubePlayer!=null)youtubePlayer.onResume();}
    @Override protected void onDestroy() { if(youtubePlayer!=null){youtubePlayer.stopLoading();youtubePlayer.destroy();youtubePlayer=null;} if(fullscreenDialog!=null)fullscreenDialog.dismiss(); if(mediaServer!=null)mediaServer.close(); releaseBackground(); if(video!=null) video.stopPlayback(); releaseDub(); network.shutdownNow(); libraryLoader.shutdownNow(); processing.shutdownNow(); if(tts!=null) {tts.stop(); tts.shutdown();} handler.removeCallbacksAndMessages(null); super.onDestroy(); }
}
