// SPDX-License-Identifier: Apache-2.0
package org.itsecq.android;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

/** Report success only after the provider has closed and returned exactly the written bytes. */
final class VerifiedDocument {
    interface Writer { OutputStream open() throws IOException; }
    interface Reader { InputStream open() throws IOException; }

    private static void checkInterrupted() throws IOException {
        if (Thread.currentThread().isInterrupted()) throw new IOException("Cancelled");
    }

    static void write(byte[] ciphertext, Writer writer, Reader reader) throws IOException {
        if (ciphertext == null || ciphertext.length == 0) throw new IOException("Missing ciphertext");
        checkInterrupted();
        try (OutputStream out = writer.open()) {
            if (out == null) throw new IOException("Missing output");
            out.write(ciphertext);
            out.flush();
        }
        checkInterrupted();
        try (InputStream in = reader.open()) {
            if (in == null) throw new IOException("Missing input");
            byte[] chunk = new byte[4096];
            int offset = 0;
            while (offset < ciphertext.length) {
                checkInterrupted();
                int count = in.read(chunk, 0, Math.min(chunk.length, ciphertext.length - offset));
                if (count <= 0) throw new IOException("Short read");
                for (int i = 0; i < count; ++i) {
                    if (chunk[i] != ciphertext[offset+i]) throw new IOException("Verification failed");
                }
                offset += count;
            }
            checkInterrupted();
            if (in.read() != -1) throw new IOException("Unexpected trailing bytes");
        }
        checkInterrupted();
    }
}
