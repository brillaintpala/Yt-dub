package com.ytdub.app;
import org.junit.Test;
import static org.junit.Assert.*;
import java.util.List;

public class SubtitleServiceTest {
    @Test public void srtAndTiming() {
        List<SubtitleService.Cue> cues=SubtitleService.parse("1\n00:00:01,000 --> 00:00:02,500\nHello\nworld\n\n2\n00:00:03,000 --> 00:00:04,000\nBye\n");
        assertEquals(2,cues.size()); assertEquals("",SubtitleService.at(cues,999)); assertEquals("Hello\nworld",SubtitleService.at(cues,1000)); assertEquals("",SubtitleService.at(cues,2500)); assertEquals("Bye",SubtitleService.at(cues,3000));
    }
    @Test public void webVttAndOverlappingCues() {
        List<SubtitleService.Cue> cues=SubtitleService.parse("WEBVTT\n\n00:01.000 --> 00:03.000 align:start\n<b>First</b>\n\n00:02.000 --> 00:04.000\nSecond\n");
        assertEquals("First\nSecond",SubtitleService.at(cues,2500));
    }
    @Test(expected=IllegalArgumentException.class) public void rejectsEmpty() { SubtitleService.parse("nothing"); }
    @Test(expected=IllegalArgumentException.class) public void rejectsBadTime() { SubtitleService.parse("00:99:00,000 --> 01:00:00,000\nno"); }
    @Test public void exportRoundTrip() {
        String s="1\n00:00:01,000 --> 00:00:02,500\nHello\n\n";
        List<SubtitleService.Cue> cues=SubtitleService.parse(s);
        assertEquals("Hello",SubtitleService.parse(SubtitleService.format(cues)).get(0).text);
        SubtitleService.validateDub(cues,100);
    }
    @Test(expected=IllegalArgumentException.class) public void rejectsOverlappingDub() {
        SubtitleService.validateDub(SubtitleService.parse("1\n00:00:01,000 --> 00:00:03,000\nA\n\n2\n00:00:02,000 --> 00:00:04,000\nB\n"),100);
    }
    @Test public void exportsWebVtt() {java.util.List<SubtitleService.Cue> cues=SubtitleService.parse("1\n00:00:01,000 --> 00:00:02,000\nHello\n");String vtt=SubtitleService.formatVtt(cues);assertTrue(vtt.startsWith("WEBVTT\n"));assertEquals("Hello",SubtitleService.parse(vtt).get(0).text);}
}
