package com.ytdub.app;

import org.junit.Test;
import static org.junit.Assert.*;
import java.nio.*;

public class PcmResamplerTest {
    @Test public void resamplesAcrossBuffers() throws Exception {
        VideoTranscriptionService.PcmResampler r=new VideoTranscriptionService.PcmResampler(48000,2,2);
        ByteBuffer in=ByteBuffer.allocate(480*4).order(ByteOrder.LITTLE_ENDIAN);
        for(int i=0;i<480;i++){in.putShort((short)1000);in.putShort((short)1000);} in.flip();
        assertEquals(320,r.convert(in).length);
        in.rewind(); assertEquals(320,r.convert(in).length);
    }
    @Test(expected=java.io.IOException.class) public void rejectsUnsupportedFormat() throws Exception {new VideoTranscriptionService.PcmResampler(48000,2,999);}
}
