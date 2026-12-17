package com.ytdub.app;
import org.junit.Test;
import static org.junit.Assert.*;
public class DownloadRangeTest {
 @Test public void acceptsCompleteRemainder()throws Exception {assertEquals(100,DownloadRange.validate("bytes 10-99/100",10,90));}
 @Test(expected=java.io.IOException.class) public void rejectsWrongStart()throws Exception {DownloadRange.validate("bytes 9-99/100",10,91);}
 @Test(expected=java.io.IOException.class) public void rejectsIncompleteRange()throws Exception {DownloadRange.validate("bytes 10-50/100",10,41);}
 @Test(expected=java.io.IOException.class) public void rejectsWrongBodyLength()throws Exception {DownloadRange.validate("bytes 10-99/100",10,80);}
 @Test(expected=java.io.IOException.class) public void rejectsUnknownTotal()throws Exception {DownloadRange.validate("bytes 10-99/*",10,90);}
    @Test public void rangeTotalEnforcesLengthEvenForChunkedResponse() throws Exception {long total=DownloadRange.validate("bytes 10-99/100",10,-1);assertEquals(100,DownloadRange.expectedTotal(206,10,-1,total));}
    @Test public void fullResponseWithoutLengthIsUnknown() throws Exception {assertEquals(-1,DownloadRange.expectedTotal(200,0,-1,-1));}
    @Test public void obsoleteWorkerCannotChangeTransferState(){assertTrue(DownloadWorker.ownsTransfer("a","a","running"));assertFalse(DownloadWorker.ownsTransfer("a","b","running"));assertFalse(DownloadWorker.ownsTransfer("a","a","paused"));assertFalse(DownloadWorker.ownsTransfer(null,"a","running"));}
}
