package com.ytdub.app;

import java.io.IOException;
import java.util.regex.*;

/** Validates a single HTTP resume response before appending any bytes. */
final class DownloadRange {
    private static final Pattern PATTERN=Pattern.compile("bytes ([0-9]+)-([0-9]+)/([0-9]+)");
    static long expectedTotal(int status,long existing,long length,long rangeTotal)throws IOException {
        if(status==206){if(rangeTotal<=existing)throw new IOException("Invalid resume total");return rangeTotal;}
        if(length<0)return -1;if(existing!=0||length>Long.MAX_VALUE-existing)throw new IOException("Invalid content length");return length;
    }
    static long validate(String header,long expectedStart,long contentLength)throws IOException {
        if(header==null)throw new IOException("Missing Content-Range");Matcher m=PATTERN.matcher(header);if(!m.matches())throw new IOException("Invalid Content-Range");
        try{long start=Long.parseLong(m.group(1)),end=Long.parseLong(m.group(2)),total=Long.parseLong(m.group(3));
            if(start!=expectedStart||end<start||end!=total-1||total<=0||contentLength>=0&&contentLength!=end-start+1)throw new IOException("Incomplete or invalid resume response");return total;
        }catch(NumberFormatException e){throw new IOException("Invalid Content-Range",e);}
    }
}
