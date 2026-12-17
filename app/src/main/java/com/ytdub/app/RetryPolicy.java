package com.ytdub.app;
import java.io.IOException;
import java.net.*;

final class RetryPolicy {
    static boolean transientNetwork(IOException e){return e instanceof SocketTimeoutException||e instanceof ConnectException||e instanceof UnknownHostException||e instanceof NoRouteToHostException||e instanceof SocketException;}
    static long delayMillis(int attempt,String retryAfter){long delay=Math.min(8000,1000L<<Math.min(3,Math.max(0,attempt)));if(retryAfter!=null)try{long seconds=Long.parseLong(retryAfter.trim());if(seconds>0)delay=Math.max(delay,Math.min(30,seconds)*1000);}catch(NumberFormatException ignored){}return delay;}
}
