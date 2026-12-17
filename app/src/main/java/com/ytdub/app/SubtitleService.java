package com.ytdub.app;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Parses common SRT and WebVTT files; timestamps are relative to the video. */
final class SubtitleService {
    private static final Pattern TIMING=Pattern.compile("^\\s*(\\d{1,3}:\\d{2}:\\d{2}[,.]\\d{3}|\\d{2}:\\d{2}[,.]\\d{3})\\s*-->\\s*(\\d{1,3}:\\d{2}:\\d{2}[,.]\\d{3}|\\d{2}:\\d{2}[,.]\\d{3})(?:\\s+.*)?$");
    static final class Cue {
        final long start,end; final String text;
        Cue(long start,long end,String text){this.start=start;this.end=end;this.text=text;}
    }
    static long timestamp(String s) {
        String[] p=s.replace(',','.').split(":");
        if(p.length!=2 && p.length!=3) throw new IllegalArgumentException("Invalid timestamp");
        long hours=p.length==3?Long.parseLong(p[0]):0;
        long minutes=Long.parseLong(p[p.length-2]); String[] seconds=p[p.length-1].split("\\.");
        long sec=Long.parseLong(seconds[0]), ms=Long.parseLong(seconds[1]);
        if(minutes>59||sec>59)throw new IllegalArgumentException("Invalid timestamp");
        return ((hours*60+minutes)*60+sec)*1000+ms;
    }
    static List<Cue> parse(String text) {
        String[] lines=text.replace("\r\n","\n").replace('\r','\n').replace("\uFEFF","").split("\n",-1);
        List<Cue> cues=new ArrayList<>();
        for(int i=0;i<lines.length;i++) {
            Matcher m=TIMING.matcher(lines[i]); if(!m.matches())continue;
            long start=timestamp(m.group(1)), end=timestamp(m.group(2)); if(end<=start)throw new IllegalArgumentException("A subtitle ends before it starts");
            StringBuilder caption=new StringBuilder();
            while(i+1<lines.length && !lines[i+1].trim().isEmpty()) {if(caption.length()>0)caption.append('\n');caption.append(lines[++i].replaceAll("<[^>]*>",""));}
            if(caption.length()>0)cues.add(new Cue(start,end,caption.toString()));
        }
        if(cues.isEmpty())throw new IllegalArgumentException("No valid SRT/VTT cues found");
        return cues;
    }
    static String format(List<Cue> cues) {
        StringBuilder out=new StringBuilder(); int i=1;
        for(Cue cue:cues) out.append(i++).append("\n").append(formatTime(cue.start)).append(" --> ").append(formatTime(cue.end)).append("\n").append(cue.text).append("\n\n");
        return out.toString();
    }
    static String formatVtt(List<Cue> cues) {
        StringBuilder out=new StringBuilder("WEBVTT\n\n");for(Cue cue:cues)out.append(formatTime(cue.start).replace(',','.')).append(" --> ").append(formatTime(cue.end).replace(',','.')).append("\n").append(cue.text).append("\n\n");return out.toString();
    }
    private static String formatTime(long t) {
        return String.format(java.util.Locale.ROOT,"%02d:%02d:%02d,%03d", t/3600000, (t/60000)%60,(t/1000)%60,t%1000);
    }
    static void validateDub(List<Cue> cues, int maxTextLength) {
        if(cues.isEmpty()) throw new IllegalArgumentException("Import subtitles first.");
        if(cues.size()>500) throw new IllegalArgumentException("At most 500 cues per dub.");
        long end=0;
        for(Cue c:cues) {
            if(c.start<end) throw new IllegalArgumentException("Cues overlap or are out of order. Edit the subtitle file first.");
            if(c.text.length()>maxTextLength) throw new IllegalArgumentException("A cue is too long for the speech engine.");
            end=c.end;
        }
    }
    static String at(List<Cue> cues,long millis) {
        StringBuilder result=new StringBuilder(); for(Cue c:cues) if(millis>=c.start&&millis<c.end) {if(result.length()>0)result.append('\n');result.append(c.text);} return result.toString();
    }
}
