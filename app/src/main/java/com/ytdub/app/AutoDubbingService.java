package com.ytdub.app;

import android.content.Context;
import android.net.Uri;
import java.io.ByteArrayOutputStream;
import java.util.*;

/** Provider-specific orchestration. Each service must be explicitly selected by the caller. */
final class AutoDubbingService {
    static List<SubtitleService.Cue> transcribeNvidia(Context context, Uri uri,String api,String language,VideoTranscriptionService.Progress progress)throws Exception {
        NvidiaAsrService client=new NvidiaAsrService(api,language);ByteArrayOutputStream chunk=new ByteArrayOutputStream();List<SubtitleService.Cue> result=new ArrayList<>();long[] offset={0},consumed={0};final int max=12*16000*2;
        class Upload {void flush()throws Exception {if(chunk.size()==0)return;byte[] pcm=chunk.toByteArray();String text=client.transcribe(pcm);long start=offset[0]+consumed[0]*1000/32000,end=start+pcm.length*1000/32000;if(!text.isEmpty())result.add(new SubtitleService.Cue(start,Math.max(start+100,end),text));consumed[0]+=pcm.length;chunk.reset();}}
        Upload upload=new Upload();VideoTranscriptionService.decode(context,uri,progress,(pcm,start)->{offset[0]=start;int p=0;while(p<pcm.length){int n=Math.min(max-chunk.size(),pcm.length-p);chunk.write(pcm,p,n);p+=n;if(chunk.size()==max)upload.flush();}});upload.flush();
        if(result.isEmpty())throw new java.io.IOException("No speech returned. Check source language and model availability.");return result;
    }
}
