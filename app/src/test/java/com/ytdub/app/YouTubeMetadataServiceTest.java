package com.ytdub.app;
import org.junit.Test;
import static org.junit.Assert.*;
public class YouTubeMetadataServiceTest {
 @Test public void supportsVideoUrls(){assertEquals("dQw4w9WgXcQ",YouTubeMetadataService.videoId("https://www.youtube.com/watch?v=dQw4w9WgXcQ&t=5"));assertEquals("dQw4w9WgXcQ",YouTubeMetadataService.videoId("https://youtu.be/dQw4w9WgXcQ"));assertEquals("dQw4w9WgXcQ",YouTubeMetadataService.videoId("https://youtube.com/shorts/dQw4w9WgXcQ"));}
 @Test(expected=IllegalArgumentException.class) public void rejectsImpersonator(){YouTubeMetadataService.videoId("https://youtube.com.evil.example/watch?v=dQw4w9WgXcQ");}
 @Test(expected=IllegalArgumentException.class) public void rejectsUserInfo(){YouTubeMetadataService.videoId("https://evil@youtube.com/watch?v=dQw4w9WgXcQ");}
 @Test(expected=IllegalArgumentException.class) public void rejectsMultipleIds(){YouTubeMetadataService.videoId("https://youtube.com/watch?v=dQw4w9WgXcQ&v=abcdefghijk");}
}
