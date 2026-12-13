// SPDX-License-Identifier: Apache-2.0
package org.itsecq.android;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
public final class AuditArchiveFormatTest {
    static byte[] envelope(String header,int tail){
        byte[] h=header.getBytes(StandardCharsets.US_ASCII);
        return Arrays.copyOf(h,h.length+tail);
    }
    static void reject(byte[] bytes)throws Exception{
        try{AuditArchiveFormat.slotId(bytes);throw new AssertionError("Invalid envelope accepted");}catch(IOException expected){}
    }
    public static void main(String[] args)throws Exception{
        InputStream stalled=new ByteArrayInputStream(new byte[]{1}){
            private boolean first=true;
            @Override public int read(byte[] b,int off,int len){
                if(first){first=false;return 0;}
                return super.read(b,off,len);
            }
        };
        try{AuditArchiveFormat.read(stalled);throw new AssertionError("Zero progress");}catch(IOException expected){}
        String id="00000000-0000-0000-0000-000000000123";
        byte[] valid=envelope("ITSECQ-AUDIT-2:"+id,28);
        if(!id.equals(AuditArchiveFormat.slotId(valid)))throw new AssertionError("UUID");
        if(!"legacy".equals(AuditArchiveFormat.slotId(envelope("ITSECQ-AUDIT-1",28))))throw new AssertionError("Legacy");
        reject(envelope("ITSECQ-CONFIG-1",64));
        reject(envelope("ITSECQ-AUDIT-2:"+id,27));
        reject(envelope("ITSECQ-AUDIT-2:../../invalid",64));
        reject(envelope("ITSECQ-AUDIT-2:AAAAAAAA-AAAA-AAAA-AAAA-AAAAAAAAAAAA",28));
        reject(new byte[AuditArchiveFormat.MAX_BYTES+1]);
        if(!Arrays.equals(valid,AuditArchiveFormat.read(new ByteArrayInputStream(valid))))throw new AssertionError("Read");
        try{AuditArchiveFormat.read(new ByteArrayInputStream(new byte[AuditArchiveFormat.MAX_BYTES+1]));throw new AssertionError("Limit");}catch(IOException expected){}
    }
}
