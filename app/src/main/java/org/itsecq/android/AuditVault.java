// SPDX-License-Identifier: Apache-2.0
package org.itsecq.android;

import android.content.Context;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.AtomicFile;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;

/** Single explicit local snapshot, authenticated encryption and atomic replacement. */
final class AuditVault {
    static final int MAX=1024*1024;
    private static final String ALIAS="itsecq_audit_v1";
    private static final byte[] AAD="ITSECQ-AUDIT-1".getBytes(StandardCharsets.US_ASCII);
    private final AtomicFile file;
    AuditVault(Context c){file=new AtomicFile(new File(c.getNoBackupFilesDir(),"audit-v1.enc"));}
    boolean exists(){return file.getBaseFile().exists()||new File(file.getBaseFile().getPath()+".bak").exists();}
    private SecretKey key(boolean create)throws Exception{
        KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);
        if(!ks.containsAlias(ALIAS)){
            if(!create||exists())throw new IOException("Missing key");
            KeyGenerator gen=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");
            gen.init(new KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT)
                .setKeySize(256).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setRandomizedEncryptionRequired(true).build());
            gen.generateKey();
        }
        return (SecretKey)ks.getKey(ALIAS,null);
    }
    void save(String json)throws Exception{
        byte[] plain=json.getBytes(StandardCharsets.UTF_8);
        if(plain.length>MAX)throw new IOException("Limit");
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.ENCRYPT_MODE,key(true));cipher.updateAAD(AAD);
        byte[] iv=cipher.getIV(), encrypted=cipher.doFinal(plain);
        if(iv.length!=12)throw new IOException("IV");
        FileOutputStream out=null;
        try{out=file.startWrite();out.write(AAD);out.write(iv);out.write(encrypted);file.finishWrite(out);out=null;}
        finally{if(out!=null)file.failWrite(out);}
        // AtomicFile.finishWrite may log rather than throw on an I/O failure; verify the result.
        if(!json.equals(load()))throw new IOException("Save verification failed");
    }
    String load()throws Exception{
        byte[] bytes;
        try(FileInputStream in=file.openRead();ByteArrayOutputStream out=new ByteArrayOutputStream()){
            byte[] buf=new byte[4096];int n;while((n=in.read(buf))!=-1){if(out.size()+n>MAX+64)throw new IOException("Limit");out.write(buf,0,n);}bytes=out.toByteArray();
        }
        if(bytes.length<AAD.length+12+16)throw new IOException("Format");
        for(int i=0;i<AAD.length;i++)if(bytes[i]!=AAD[i])throw new IOException("Format");
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE,key(false),new GCMParameterSpec(128,bytes,AAD.length,12));cipher.updateAAD(AAD);
        return new String(cipher.doFinal(bytes,AAD.length+12,bytes.length-AAD.length-12),StandardCharsets.UTF_8);
    }
    void delete()throws Exception{
        // Destroy key before deleting ciphertext; no claim of forensic erasure of RAM or exports.
        KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);ks.deleteEntry(ALIAS);file.delete();
        if(exists())throw new IOException("Delete failed");
    }
}
