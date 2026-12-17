package com.ytdub.app;

import android.content.Context;
import android.media.*;
import android.net.Uri;
import org.json.*;
import org.vosk.Model;
import org.vosk.Recognizer;
import java.io.IOException;
import java.nio.*;
import java.util.*;

/** Offline Vosk transcription. Decodes and processes audio incrementally, not the whole video. */
final class VideoTranscriptionService {
    interface Progress {void update(long positionMs,long durationMs);}
    interface AudioSink {void accept(byte[] pcm,long offsetMs) throws Exception;}
    static List<SubtitleService.Cue> transcribe(Context context,Uri video,Progress progress) throws Exception {
        try(Model model=new Model(VoskModelManager.installed(context).getAbsolutePath()); Recognizer recognizer=new Recognizer(model,16000)) {
            recognizer.setWords(true); List<SubtitleService.Cue> cues=new ArrayList<>(); long[] offset={0};
            decode(context,video,progress,(pcm,start)->{offset[0]=start;if(recognizer.acceptWaveForm(pcm,pcm.length))append(cues,recognizer.getResult(),start);});
            append(cues,recognizer.getFinalResult(),offset[0]);if(cues.isEmpty())throw new IOException("No speech was recognized. Check the model language and audio track.");return cues;
        }
    }
    /** Delivers small PCM chunks; never buffers the full media. */
    static void decode(Context context,Uri video,Progress progress,AudioSink sink)throws Exception {
        MediaExtractor extractor=new MediaExtractor(); MediaCodec codec=null;
        try {
            extractor.setDataSource(context,video,null); int track=-1;
            for(int i=0;i<extractor.getTrackCount();i++){String mime=extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME); if(mime!=null&&mime.startsWith("audio/")){track=i;break;}}
            if(track<0)throw new IOException("No supported audio track found in video");
            extractor.selectTrack(track); MediaFormat format=extractor.getTrackFormat(track); String mime=format.getString(MediaFormat.KEY_MIME);
            long duration=format.containsKey(MediaFormat.KEY_DURATION)?format.getLong(MediaFormat.KEY_DURATION)/1000:0;
            codec=MediaCodec.createDecoderByType(mime); codec.configure(format,null,null,0);codec.start();
            boolean inputDone=false,outputDone=false;MediaCodec.BufferInfo info=new MediaCodec.BufferInfo(); int rate=format.getInteger(MediaFormat.KEY_SAMPLE_RATE), channels=format.getInteger(MediaFormat.KEY_CHANNEL_COUNT), encoding=AudioFormat.ENCODING_PCM_16BIT; PcmResampler resampler=new PcmResampler(rate,channels,encoding); long offsetMs=-1;
            while(!outputDone){
                if(Thread.currentThread().isInterrupted())throw new InterruptedException("Transcription cancelled");
                if(!inputDone){int index=codec.dequeueInputBuffer(10000); if(index>=0){ByteBuffer buffer=codec.getInputBuffer(index); int size=extractor.readSampleData(buffer,0);if(size<0){codec.queueInputBuffer(index,0,0,0,MediaCodec.BUFFER_FLAG_END_OF_STREAM);inputDone=true;} else {codec.queueInputBuffer(index,0,size,extractor.getSampleTime(),0);extractor.advance();}}}
                int index=codec.dequeueOutputBuffer(info,10000);
                if(index==MediaCodec.INFO_OUTPUT_FORMAT_CHANGED){MediaFormat output=codec.getOutputFormat();rate=output.getInteger(MediaFormat.KEY_SAMPLE_RATE);channels=output.getInteger(MediaFormat.KEY_CHANNEL_COUNT);encoding=output.containsKey(MediaFormat.KEY_PCM_ENCODING)?output.getInteger(MediaFormat.KEY_PCM_ENCODING):AudioFormat.ENCODING_PCM_16BIT;resampler=new PcmResampler(rate,channels,encoding);}
                else if(index>=0){
                    if(info.size>0){if(offsetMs<0)offsetMs=Math.max(0,info.presentationTimeUs/1000);ByteBuffer buffer=codec.getOutputBuffer(index);buffer.position(info.offset);buffer.limit(info.offset+info.size);byte[] pcm=resampler.convert(buffer.slice().order(ByteOrder.LITTLE_ENDIAN));if(pcm.length>0) sink.accept(pcm,offsetMs);progress.update(info.presentationTimeUs/1000,duration);}
                    outputDone=(info.flags&MediaCodec.BUFFER_FLAG_END_OF_STREAM)!=0;codec.releaseOutputBuffer(index,false);
                }
            }
        } finally {if(codec!=null){try{codec.stop();}catch(Exception ignored){} codec.release();}extractor.release();}
    }
    private static void append(List<SubtitleService.Cue> cues,String json,long offset) throws JSONException {
        JSONArray words=new JSONObject(json).optJSONArray("result");if(words==null)return;StringBuilder text=new StringBuilder();long start=0,end=0;
        for(int i=0;i<words.length();i++){JSONObject w=words.getJSONObject(i);String word=w.optString("word","").trim();if(word.isEmpty())continue;long a=offset+Math.round(w.optDouble("start",0)*1000),b=offset+Math.round(w.optDouble("end",0)*1000); if(text.length()==0)start=a;else text.append(' ');text.append(word);end=Math.max(a+100,b);
            if(text.length()>=55 || end-start>=5000 || i==words.length()-1){long s=Math.max(start,cues.isEmpty()?0:cues.get(cues.size()-1).end);long e=Math.max(s+100,end);cues.add(new SubtitleService.Cue(s,e,text.toString()));text.setLength(0);}}
    }
    /** Nearest-neighbour downsampling with continuous phase. Audio is downmixed to 16-bit mono. */
    static final class PcmResampler {
        private final int rate,channels,encoding,bytesPerSample;private long inputFrames,outputFrames;
        PcmResampler(int rate,int channels,int encoding) throws IOException {if(rate<8000||rate>192000||channels<1||channels>8)throw new IOException("Unsupported audio format");if(encoding!=AudioFormat.ENCODING_PCM_16BIT&&encoding!=AudioFormat.ENCODING_PCM_FLOAT)throw new IOException("Unsupported decoded PCM encoding: "+encoding);this.rate=rate;this.channels=channels;this.encoding=encoding;bytesPerSample=encoding==AudioFormat.ENCODING_PCM_FLOAT?4:2;}
        byte[] convert(ByteBuffer data){int frames=data.remaining()/(channels*bytesPerSample);java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream();for(int i=0;i<frames;i++){float value=0;for(int c=0;c<channels;c++)value+=encoding==AudioFormat.ENCODING_PCM_FLOAT?data.getFloat():data.getShort()/32768f;value=Math.max(-1,Math.min(1,value/channels));long frame=inputFrames++;while(outputFrames*rate/16000<=frame){short sample=(short)(value*32767);out.write(sample&255);out.write((sample>>8)&255);outputFrames++;}}return out.toByteArray();}
    }
}
