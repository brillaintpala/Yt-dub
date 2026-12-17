package com.ytdub.app;

import java.io.IOException;
import java.util.regex.*;

/** Validates a single HTTP resume response before appending any bytes. */
final class DownloadRange {
    private static final Pattern PATTERN=Pattern.compile("bytes ([0-9]+)-([0-9]+)/([0-9]+)");
    static long validate(String header,long expectedStart,long contentLength)throws IOException {
        if(header==null)throw new IOException("Missing Content-Range");Matcher m=PATTERN.matcher(header);if(!m.matches())throw new IOException("Invalid Content-Range");
        try{long start=Long.parseLong(m.group(1)),end=Long.parseLong(m.group(2)),total=Long.parseLong(m.group(3));
            if(start!=expectedStart||end<start||end!=total-1||total<=0||contentLength>=0&&contentLength!=end-start+1)throw new IOException("Incomplete or invalid resume response");return total;
        }catch(NumberFormatException e){throw new IOException("Invalid Content-Range",e);}
    }
}
