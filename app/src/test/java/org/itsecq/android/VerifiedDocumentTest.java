// SPDX-License-Identifier: Apache-2.0
package org.itsecq.android;

import java.io.*;
import java.util.Arrays;
import org.junit.Test;
import static org.junit.Assert.*;

public class VerifiedDocumentTest {
    private final byte[] payload = new byte[9001];

    @Test public void fragmentedReadAfterClose() throws Exception {
        Arrays.fill(payload, (byte)42);
        boolean[] closed = {false};
        ByteArrayOutputStream output = new ByteArrayOutputStream(){
            @Override public void close(){ closed[0] = true; }
        };
        VerifiedDocument.write(payload, () -> output, () -> {
            assertTrue(closed[0]);
            return new ByteArrayInputStream(output.toByteArray()){
                @Override public int read(byte[] b,int off,int len){return super.read(b,off,Math.min(len,7));}
            };
        });
    }

    @Test public void rejectWrongBytesAndMissingStreams(){
        byte[] changed = payload.clone();
        changed[4096] = 1;
        for (byte[] bytes : new byte[][]{changed, Arrays.copyOf(payload,9000), Arrays.copyOf(payload,9002)})
            assertThrows(IOException.class, () -> VerifiedDocument.write(payload,ByteArrayOutputStream::new,()->new ByteArrayInputStream(bytes)));
        assertThrows(IOException.class, () -> VerifiedDocument.write(payload,()->null,()->null));
        assertThrows(IOException.class, () -> VerifiedDocument.write(payload,ByteArrayOutputStream::new,()->null));
        assertThrows(IOException.class, () -> VerifiedDocument.write(payload,ByteArrayOutputStream::new,()->new ByteArrayInputStream(payload){
            @Override public int read(byte[] b,int off,int len){return 0;}
        }));
    }

    @Test public void providerFailureAndRevocation(){
        assertThrows(IOException.class, () -> VerifiedDocument.write(payload,()->new ByteArrayOutputStream(){
            @Override public void close() throws IOException {throw new IOException("Provider failure");}
        },()->{throw new AssertionError("Reader opened after failure");}));
        assertThrows(SecurityException.class, () -> VerifiedDocument.write(payload,ByteArrayOutputStream::new,
            ()->{throw new SecurityException("Grant revoked");}));
    }

    @Test public void cancellationBeforeOpening(){
        Thread.currentThread().interrupt();
        try {
            assertThrows(IOException.class, () -> VerifiedDocument.write(payload,()->{throw new AssertionError("Unexpected write");},()->null));
            assertTrue(Thread.currentThread().isInterrupted());
        } finally {Thread.interrupted();}
    }
}
