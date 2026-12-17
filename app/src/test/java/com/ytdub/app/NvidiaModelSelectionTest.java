package com.ytdub.app;
import org.junit.Test;
import static org.junit.Assert.*;
import java.util.Arrays;
public class NvidiaModelSelectionTest {
 @Test public void usesOnlyDiscoveredChatCandidates(){assertEquals("nvidia/example-instruct",NvidiaApiService.suggestChatModel(Arrays.asList("nvidia/guard-instruct","other/chat-model","nvidia/example-instruct")));}
 @Test public void emptyWhenNoCandidate(){assertEquals("",NvidiaApiService.suggestChatModel(Arrays.asList("nvidia/embedding","audio/model")));}
}
