// SPDX-License-Identifier: Apache-2.0
package org.itsecq.android;
import java.util.*;
import java.io.*;
public final class BackupBundleTest {
    static void check(boolean ok){if(!ok)throw new AssertionError();}
    static void reject(byte[] data)throws Exception{
        try{BackupBundle.decode(data);throw new AssertionError("Invalid bundle");}catch(IOException expected){}
    }
    public static void main(String[] args)throws Exception{
        InputStream stalled=new ByteArrayInputStream(new byte[]{1}){
            private boolean first=true;
            @Override public int read(byte[] b,int off,int len){
                if(first){first=false;return 0;}
                return super.read(b,off,len);
            }
        };
        try{BackupBundle.read(stalled);throw new AssertionError("Zero progress");}catch(IOException expected){}
        List<String> audits=Arrays.asList("{\"a\":\"Català\"}","{\"b\":\"中文\"}");
        byte[] plain=BackupBundle.encode("{\"language\":\"ca\"}",audits);
        BackupBundle decoded=BackupBundle.decode(plain);check(decoded.audits.equals(audits)&&decoded.config.contains("ca"));
        check(BackupBundle.decode(BackupBundle.encode("{}",Collections.emptyList())).audits.isEmpty());
        reject(Arrays.copyOf(plain,plain.length-1));reject(Arrays.copyOf(plain,plain.length+1));
        byte[] bad=plain.clone();bad[7]=21;reject(bad);
        try{BackupBundle.encode("{}",Collections.nCopies(21,"{}"));throw new AssertionError();}catch(IOException expected){}
        try{BackupBundle.encode("{}",Collections.nCopies(9,"x".repeat(1024*1024)));throw new AssertionError();}catch(IOException expected){}
        char[] pass="test-fixture-bundle-password".toCharArray();
        byte[] encrypted=PortableAudit.encryptPayload(plain,pass,true);
        check(Arrays.equals(plain,PortableAudit.decryptPayload(encrypted,pass,true)));
        // Exercise the same provider read -> decrypt -> decode path as full restore.
        // Early EOF can look like a successful read. Never accept a partial bundle.
        InputStream truncated=new ByteArrayInputStream(encrypted,0,encrypted.length-1);
        try{
            BackupBundle.decode(PortableAudit.decryptPayload(BackupBundle.read(truncated),pass,true));
            throw new AssertionError("Truncated backup accepted");
        }catch(javax.crypto.AEADBadTagException expected){}
        InputStream retry=new ByteArrayInputStream(encrypted){
            @Override public int read(byte[] b,int off,int len){
                return super.read(b,off,Math.min(3,len));
            }
        };
        BackupBundle recovered=BackupBundle.decode(PortableAudit.decryptPayload(BackupBundle.read(retry),pass,true));
        check(recovered.audits.equals(audits)&&recovered.config.equals(decoded.config));
        try{PortableAudit.decrypt(encrypted,pass);throw new AssertionError();}catch(IOException expected){}
        try{PortableAudit.decryptPayload(PortableAudit.encrypt("{}",pass),pass,true);throw new AssertionError();}catch(IOException expected){}
        encrypted[encrypted.length-1]^=1;
        try{PortableAudit.decryptPayload(encrypted,pass,true);throw new AssertionError();}catch(java.security.GeneralSecurityException expected){}
        Arrays.fill(pass,'\0');
    }
}
