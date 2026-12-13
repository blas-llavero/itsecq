// SPDX-License-Identifier: Apache-2.0
package org.itsecq.android;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

/** Strict, bounded envelope recognition; authentication is performed by AES-GCM in AuditVault. */
final class AuditArchiveFormat {
    private static final String LEGACY="ITSECQ-AUDIT-1", PREFIX="ITSECQ-AUDIT-2:";
    static final int MAX_BYTES=1024*1024+128;
    static String slotId(byte[] bytes)throws IOException{
        if(bytes==null||bytes.length>MAX_BYTES)throw new IOException("Size");
        if(matches(bytes,LEGACY)&&bytes.length>=LEGACY.length()+12+16)return "legacy";
        if(matches(bytes,PREFIX)&&bytes.length>=PREFIX.length()+36+12+16){
            String id=new String(bytes,PREFIX.length(),36,StandardCharsets.US_ASCII);
            try{if(UUID.fromString(id).toString().equals(id))return id;}catch(IllegalArgumentException ignored){}
        }
        throw new IOException("Invalid envelope");
    }
    private static boolean matches(byte[] bytes,String prefix){
        byte[] expected=prefix.getBytes(StandardCharsets.US_ASCII);
        if(bytes.length<expected.length)return false;
        for(int i=0;i<expected.length;i++)if(bytes[i]!=expected[i])return false;
        return true;
    }
    static byte[] read(InputStream input)throws IOException{
        if(input==null)throw new IOException("Missing input");
        ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] b=new byte[4096];int n;
        while((n=input.read(b))!=-1){
            if(n==0||Thread.currentThread().isInterrupted()||out.size()+n>MAX_BYTES)throw new IOException("Size or interrupted");
            out.write(b,0,n);
        }
        return out.toByteArray();
    }
}
