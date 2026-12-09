// SPDX-License-Identifier: Apache-2.0
package org.itsecq.android;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Arrays;
import javax.crypto.Cipher;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;

/** Portable single-audit envelope, independent of the Android Keystore.
 * Format v1 fixes KDF parameters to avoid attacker-controlled work factors.
 */
final class PortableAudit {
    private static final byte[] MAGIC="ITSECQ-PORTABLE-1".getBytes(StandardCharsets.US_ASCII), BUNDLE="ITSECQ-BACKUP-001".getBytes(StandardCharsets.US_ASCII);
    private static final int SALT=16, IV=12, TAG=16, ITERATIONS=600000;
    private static final int HEADER=MAGIC.length+SALT+IV;
    static final int MAX_PLAIN=1024*1024, MAX_BYTES=HEADER+MAX_PLAIN+TAG;
    static final int MIN_PASSWORD=16, MAX_PASSWORD=256;
    static final int MAX_BUNDLE_PLAIN=8*1024*1024, MAX_BUNDLE_BYTES=HEADER+MAX_BUNDLE_PLAIN+TAG;
    private static final SecureRandom RNG=new SecureRandom();
    private static void validatePassword(char[] password)throws IOException{
        if(password==null||password.length<MIN_PASSWORD||password.length>MAX_PASSWORD)throw new IOException("Password length");
    }
    private static byte[] derive(char[] password,byte[] salt)throws Exception{
        PBEKeySpec spec=new PBEKeySpec(password,salt,ITERATIONS,256);
        try{return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();}
        finally{spec.clearPassword();}
    }
    static byte[] encrypt(String json,char[] password)throws Exception{
        validatePassword(password);
        byte[] plain=json.getBytes(StandardCharsets.UTF_8);
        try{return encryptPayload(plain,password,false);}finally{Arrays.fill(plain,(byte)0);}
    }
    static byte[] encryptPayload(byte[] plain,char[] password,boolean bundle)throws Exception{
        validatePassword(password);
        byte[] magic=bundle?BUNDLE:MAGIC;
        int max=bundle?MAX_BUNDLE_PLAIN:MAX_PLAIN;
        byte[] key=null;
        try{
            if(plain==null||plain.length==0||plain.length>max)throw new IOException("Size");
            byte[] salt=new byte[SALT],iv=new byte[IV];RNG.nextBytes(salt);RNG.nextBytes(iv);
            byte[] header=ByteBuffer.allocate(HEADER).put(magic).put(salt).put(iv).array();
            key=derive(password,salt);
            Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE,new SecretKeySpec(key,"AES"),new GCMParameterSpec(128,iv));cipher.updateAAD(header);
            byte[] encrypted=cipher.doFinal(plain);
            return ByteBuffer.allocate(header.length+encrypted.length).put(header).put(encrypted).array();
        }finally{if(key!=null)Arrays.fill(key,(byte)0);}
    }
    static String decrypt(byte[] data,char[] password)throws Exception{
        byte[] plain=decryptPayload(data,password,false);
        try{return StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(plain)).toString();}
        finally{Arrays.fill(plain,(byte)0);}
    }
    static byte[] decryptPayload(byte[] data,char[] password,boolean bundle)throws Exception{
        validatePassword(password);
        byte[] magic=bundle?BUNDLE:MAGIC;
        int max=bundle?MAX_BUNDLE_PLAIN:MAX_PLAIN;
        if(data==null||data.length<HEADER+TAG+1||data.length>HEADER+max+TAG)throw new IOException("Size");
        for(int i=0;i<magic.length;i++)if(data[i]!=magic[i])throw new IOException("Format");
        byte[] salt=Arrays.copyOfRange(data,MAGIC.length,MAGIC.length+SALT);
        byte[] iv=Arrays.copyOfRange(data,MAGIC.length+SALT,HEADER);
        byte[] key=derive(password,salt),plain=null;
        try{
            Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE,new SecretKeySpec(key,"AES"),new GCMParameterSpec(128,iv));cipher.updateAAD(data,0,HEADER);
            plain=cipher.doFinal(data,HEADER,data.length-HEADER);
            if(plain.length==0||plain.length>max){Arrays.fill(plain,(byte)0);throw new IOException("Size");}
            return plain;
        }finally{Arrays.fill(key,(byte)0);}
    }
}
