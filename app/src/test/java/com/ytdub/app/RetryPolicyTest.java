package com.ytdub.app;
import org.junit.Test;
import static org.junit.Assert.*;
public class RetryPolicyTest {
 @Test public void exponentialAndBounded(){assertEquals(1000,RetryPolicy.delayMillis(0,null));assertEquals(4000,RetryPolicy.delayMillis(2,null));assertEquals(30000,RetryPolicy.delayMillis(0,"999999"));assertEquals(1000,RetryPolicy.delayMillis(0,"-1"));assertEquals(1000,RetryPolicy.delayMillis(0,"tomorrow"));}
 @Test public void retriesTransientOnly(){assertTrue(RetryPolicy.transientNetwork(new java.net.SocketTimeoutException()));assertFalse(RetryPolicy.transientNetwork(new java.io.IOException("HTTP 401")));}
}
