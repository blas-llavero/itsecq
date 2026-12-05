// SPDX-License-Identifier: Apache-2.0
package org.itsecq.android;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;

/** Encrypted additional copies in a user-selected SAF folder. Internal vault remains authoritative. */
final class FolderArchive {
    private static final String KEY="itsecq_config_archive_v1";
    private static final byte[] AAD="ITSECQ-CONFIG-1".getBytes(StandardCharsets.US_ASCII);
    private final Context context;
    FolderArchive(Context c){context=c.getApplicationContext();}
    private SharedPreferences prefs(){return context.getSharedPreferences("archive_folder",Context.MODE_PRIVATE);}
    Uri selected(){String value=prefs().getString("uri","");return value.isEmpty()?null:Uri.parse(value);}
    void select(Uri uri){if(!prefs().edit().putString("uri",uri.toString()).commit())throw new IllegalStateException("Preference");}
    String label(){Uri uri=selected();return uri==null?"":uri.getAuthority()+" / "+DocumentsContract.getTreeDocumentId(uri);}
    private static byte[] configCipher(String json)throws Exception{
        KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);
        if(!ks.containsAlias(KEY)){
            KeyGenerator gen=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");
            gen.init(new KeyGenParameterSpec.Builder(KEY,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT)
                .setKeySize(256).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setRandomizedEncryptionRequired(true).build());gen.generateKey();
        }
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.ENCRYPT_MODE,(javax.crypto.SecretKey)ks.getKey(KEY,null));cipher.updateAAD(AAD);
        ByteArrayOutputStream out=new ByteArrayOutputStream();out.write(AAD);out.write(cipher.getIV());out.write(cipher.doFinal(json.getBytes(StandardCharsets.UTF_8)));return out.toByteArray();
    }
    void saveConfig(Uri tree,String json)throws Exception{write(tree,"configuration",configCipher(json));}
    void saveAudit(Uri tree,String id,byte[] encrypted)throws Exception{write(tree,"audit-"+id,encrypted);}
    private void write(Uri tree,String logical,byte[] bytes)throws Exception{
        if(tree==null) return;
        // Never overwrite an existing document before verifying the new encrypted copy.
        String ref="doc:"+tree+":"+logical;
        String old=prefs().getString(ref,"");
        Uri parent=DocumentsContract.buildDocumentUriUsingTree(tree,DocumentsContract.getTreeDocumentId(tree));
        Uri fresh=DocumentsContract.createDocument(context.getContentResolver(),parent,"application/octet-stream","itsecq-"+logical+"-"+java.util.UUID.randomUUID()+".enc");
        if(fresh==null)throw new IOException("Create");
        boolean committed=false;
        try{
            try(OutputStream out=context.getContentResolver().openOutputStream(fresh,"w")){
                if(out==null)throw new IOException("Write");out.write(bytes);out.flush();
            }
            try(InputStream in=context.getContentResolver().openInputStream(fresh)){
                if(in==null)throw new IOException("Read");
                int offset=0,n;byte[] b=new byte[4096];while((n=in.read(b))!=-1){
                    if(offset+n>bytes.length)throw new IOException("Size");
                    for(int i=0;i<n;i++)if(b[i]!=bytes[offset+i])throw new IOException("Verification");
                    offset+=n;
                }if(offset!=bytes.length)throw new IOException("Size");
            }
            if(!prefs().edit().putString(ref,fresh.toString()).commit())throw new IOException("Index");
            committed=true;
            if(!old.isEmpty()&&!old.equals(fresh.toString())&&!DocumentsContract.deleteDocument(context.getContentResolver(),Uri.parse(old)))throw new IOException("Old copy retained");
        }finally{if(!committed)try{DocumentsContract.deleteDocument(context.getContentResolver(),fresh);}catch(Exception ignored){}}
    }
}
