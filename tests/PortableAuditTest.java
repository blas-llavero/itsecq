// SPDX-License-Identifier: Apache-2.0
package org.itsecq.android;
import java.util.Arrays;
public final class PortableAuditTest {
    static void reject(byte[] data,char[] pass)throws Exception{
        try{PortableAudit.decrypt(data,pass);throw new AssertionError("Invalid backup accepted");}catch(java.io.IOException|java.security.GeneralSecurityException expected){}
    }
    public static void main(String[] args)throws Exception{
        char[] pass="test-fixture-unique-passphrase".toCharArray(),wrong="different-fixture-passphrase".toCharArray();
        String json="{\"company\":\"Prova català 中文 العربية\"}";
        byte[] a=PortableAudit.encrypt(json,pass),b=PortableAudit.encrypt(json,pass);
        if(Arrays.equals(a,b)||!json.equals(PortableAudit.decrypt(a,pass))||!json.equals(PortableAudit.decrypt(b,pass)))throw new AssertionError("Round trip/randomness");
        reject(a,wrong);
        byte[] tampered=a.clone();tampered[tampered.length-1]^=1;reject(tampered,pass);
        tampered=a.clone();tampered[17]^=1;reject(tampered,pass);
        reject(Arrays.copyOf(a,a.length-1),pass);
        reject(new byte[PortableAudit.MAX_BYTES+1],pass);
        reject(a,"short".toCharArray());
        try{PortableAudit.encrypt("x","short".toCharArray());throw new AssertionError("Short password");}catch(java.io.IOException expected){}
        Arrays.fill(pass,'\0');Arrays.fill(wrong,'\0');
    }
}
