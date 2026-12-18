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

/** Independent encrypted audit slots with legacy snapshot compatibility. */
final class AuditVault {
    static final int MAX=1024*1024;
    static final int MAX_SLOTS=20;
    private static final Object LOCK=new Object();
    private final String alias,id;
    private final byte[] aad;
    private final AtomicFile file;
    private final File directory;
    AuditVault(Context c){this(c.getNoBackupFilesDir(),"legacy");}
    private AuditVault(File directory,String id){
        if(!"legacy".equals(id)&&!java.util.UUID.fromString(id).toString().equals(id))throw new IllegalArgumentException("Slot");
        this.directory=directory;this.id=id;
        boolean legacy="legacy".equals(id);
        alias=legacy?"itsecq_audit_v1":"itsecq_audit_v2_"+id;
        aad=(legacy?"ITSECQ-AUDIT-1":"ITSECQ-AUDIT-2:"+id).getBytes(StandardCharsets.US_ASCII);
        file=new AtomicFile(new File(directory,legacy?"audit-v1.enc":"audit-v2-"+id+".enc"));
    }
    // Dedicated key and file outside the audit slot and archive namespaces.
    private AuditVault(File directory){
        this.directory=directory;id="guidance";
        alias="itsecq_guidance_v1";
        aad="ITSECQ-GUIDANCE-1".getBytes(StandardCharsets.US_ASCII);
        file=new AtomicFile(new File(directory,"guidance-v1.enc"));
    }
    void saveGuidance(String json)throws Exception{
        synchronized(LOCK){new AuditVault(directory).saveInternal(json);}
    }
    String readGuidance()throws Exception{
        synchronized(LOCK){
            AuditVault draft=new AuditVault(directory);
            return draft.exists()?draft.loadInternal():null;
        }
    }
    void removeGuidance()throws Exception{
        synchronized(LOCK){new AuditVault(directory).deleteInternal();}
    }
    static final class Slot {
        final String id,company,scope,domain,date,name;final boolean readable;
        Slot(String id,String company,String scope,String domain,String date,String name,boolean readable){this.id=id;this.company=company;this.scope=scope;this.domain=domain;this.date=date;this.name=name;this.readable=readable;}
    }
    private java.util.Set<String> ids()throws Exception{
        recoverRestore();
        java.util.Set<String> result=new java.util.TreeSet<>();
        File[] entries=directory.listFiles();if(entries==null)throw new IOException("Directory");
        for(File entry:entries){
            String name=entry.getName();
            if(name.equals("audit-v1.enc")||name.equals("audit-v1.enc.bak"))result.add("legacy");
            else if(name.matches("audit-v2-[0-9a-f-]{36}\\.enc(?:\\.bak)?")){
                String value=name.substring(9,45);
                try{if(java.util.UUID.fromString(value).toString().equals(value))result.add(value);}catch(IllegalArgumentException ignored){}
            }
        }
        if(result.size()>MAX_SLOTS+1)throw new IOException("Slot limit");
        return result;
    }
    java.util.List<Slot> list()throws Exception{
        synchronized(LOCK){
            java.util.List<Slot> result=new java.util.ArrayList<>();
            for(String key:ids()){
                try{
                    org.json.JSONObject o=SourcePayload.parseObject(new AuditVault(directory,key).loadInternal(),MAX);
                    if(o.getInt("schema")!=1)throw new IOException("Schema");
                    result.add(new Slot(key,o.getString("company"),o.getString("scope"),o.getString("domain"),o.optString("savedUtc",""),o.optString("auditName",o.getString("company")),true));
                }catch(Exception e){result.add(new Slot(key,"","","","","",false));}
            }
            result.sort((a,b)->{int cmp=b.date.compareTo(a.date);return cmp!=0?cmp:a.id.compareTo(b.id);});
            return result;
        }
    }
    String saveNew(String json)throws Exception{
        synchronized(LOCK){
            if(ids().size()>=MAX_SLOTS)throw new IOException("Slot limit");
            String id=java.util.UUID.randomUUID().toString();
            AuditVault target=new AuditVault(directory,id);
            if(target.exists())throw new IOException("Collision");
            target.saveInternal(json);return id;
        }
    }
    java.util.List<String> exportAll()throws Exception{
        synchronized(LOCK){
            java.util.List<String> result=new java.util.ArrayList<>();long bytes=0;
            for(String id:ids()){
                if(result.size()>=MAX_SLOTS)throw new IOException("Slot limit");
                String json=new AuditVault(directory,id).loadInternal();
                bytes+=json.getBytes(StandardCharsets.UTF_8).length+4L;
                if(bytes>BackupBundle.MAX_TOTAL)throw new IOException("Bundle limit");
                result.add(json);
            }
            return result;
        }
    }
    // All callers hold LOCK. Only ciphertext and random slot IDs enter these
    // app-private directories. A directory rename commits the entire batch.
    static final String PENDING="restore-v1.pending", READY="restore-v1.ready";

    private void recoverRestore()throws Exception{
        File pending=new File(directory,PENDING),ready=new File(directory,READY);
        if(pending.exists()&&ready.exists())throw new IOException("Conflicting restore states");
        if(pending.exists())finishRestore(pending,false);
        if(ready.exists())finishRestore(ready,true);
    }
    private void finishRestore(File batch,boolean committed)throws Exception{
        File[] entries=batch.listFiles();
        if(entries==null||entries.length>MAX_SLOTS*4)throw new IOException("Restore directory");
        java.util.Set<String> keys=new java.util.TreeSet<>();
        for(File entry:entries){
            String name=entry.getName();
            if(!entry.isFile()||!name.matches("audit-v2-[0-9a-f-]{36}\\.enc"+(committed?"":"(?:\\.bak|\\.new|\\.reserved)?")))
                throw new IOException("Unexpected restore entry");
            String key=name.substring(9,45);
            if(!java.util.UUID.fromString(key).toString().equals(key))throw new IOException("Restore ID");
            keys.add(key);
        }
        if(keys.size()>MAX_SLOTS)throw new IOException("Restore size");
        // Validate every destination before modifying any file or key.
        for(String key:keys){
            if(new AuditVault(directory,key).exists())throw new IOException("Restore collision");
        }
        for(String key:keys){
            AuditVault staged=new AuditVault(batch,key);
            File source=staged.file.getBaseFile();
            if(committed){
                if(!source.renameTo(new File(directory,source.getName())))throw new IOException("Restore move");
            }else{
                staged.deleteInternal();
                for(String suffix:new String[]{".new",".reserved"}){
                    File extra=new File(source.getPath()+suffix);
                    if(extra.exists()&&!extra.delete())throw new IOException("Restore cleanup");
                }
            }
        }
        if(!batch.delete())throw new IOException("Restore directory cleanup");
    }
    static final class RestorePlan {
        final int room, unreadable;
        final boolean[] include;
        RestorePlan(int room,int unreadable,boolean[] include){
            this.room=room;this.unreadable=unreadable;this.include=include;
        }
    }

    // Exact equality only. Keep the bounded input in memory, read one local slot at a time.
    RestorePlan planRestore(java.util.List<String> incoming)throws Exception{
        synchronized(LOCK){
            java.util.Set<String> keys=ids();
            java.util.Set<String> pending=new java.util.HashSet<>(incoming);
            int unreadable=0;
            for(String key:keys){
                try{pending.remove(new AuditVault(directory,key).loadInternal());}
                catch(Exception e){unreadable++;}
            }
            boolean[] include=new boolean[incoming.size()];
            for(int i=0;i<include.length;i++)include[i]=pending.remove(incoming.get(i));
            return new RestorePlan(MAX_SLOTS-keys.size(),unreadable,include);
        }
    }

    void saveUnique(java.util.List<String> audits)throws Exception{
        synchronized(LOCK){
            if(audits.isEmpty())return;
            RestorePlan current=planRestore(audits);
            for(boolean keep:current.include)if(!keep)throw new IOException("Restore selection changed");
            saveMany(audits);
        }
    }

    void saveMany(java.util.List<String> audits)throws Exception{
        synchronized(LOCK){
            if(audits.size()>MAX_SLOTS-ids().size())throw new IOException("Slot limit");
            if(audits.isEmpty())return;
            File pending=new File(directory,PENDING),ready=new File(directory,READY);
            if(!pending.mkdir())throw new IOException("Restore staging");
            try{
                for(String json:audits){
                    String key=java.util.UUID.randomUUID().toString();
                    AuditVault target=new AuditVault(pending,key);
                    if(new AuditVault(directory,key).exists()||target.exists())throw new IOException("Collision");
                    // Reserve the ID before key creation so even a process death
                    // before startWrite leaves a discoverable cleanup record.
                    File marker=new File(target.file.getBaseFile().getPath()+".reserved");
                    if(!marker.createNewFile())throw new IOException("Restore reservation");
                    target.saveInternal(json);
                    if(!marker.delete())throw new IOException("Restore reservation cleanup");
                }
                if(ready.exists()||!pending.renameTo(ready))throw new IOException("Restore commit");
            }catch(Exception failure){
                try{finishRestore(pending,false);}catch(Exception rollback){failure.addSuppressed(rollback);}
                throw failure;
            }
            // Once committed, retry remaining moves at the next enumeration.
            // Never undo or overwrite slots already moved into the vault.
            finishRestore(ready,true);
        }
    }
    void replace(Slot slot,String json)throws Exception{
        synchronized(LOCK){
            AuditVault target=new AuditVault(directory,slot.id);
            org.json.JSONObject old=SourcePayload.parseObject(target.loadInternal(),MAX),next=SourcePayload.parseObject(json,MAX);
            for(String key:new String[]{"company","scope","domain"})if(!old.getString(key).equals(next.getString(key)))throw new IOException("Scope mismatch");
            if(!old.optString("auditName",old.getString("company")).equals(next.optString("auditName",next.getString("company"))))throw new IOException("Name mismatch");
            target.saveInternal(json);
        }
    }
    byte[] encryptedCopy(String id)throws Exception{
        synchronized(LOCK){
            AuditVault target=new AuditVault(directory,id);target.loadInternal();
            try(FileInputStream in=target.file.openRead();ByteArrayOutputStream out=new ByteArrayOutputStream()){
                byte[] b=new byte[4096];int n;while((n=in.read(b))!=-1){if(out.size()+n>MAX+128)throw new IOException("Limit");out.write(b,0,n);}return out.toByteArray();
            }
        }
    }
    String read(Slot slot)throws Exception{synchronized(LOCK){return new AuditVault(directory,slot.id).loadInternal();}}
    void remove(Slot slot)throws Exception{synchronized(LOCK){new AuditVault(directory,slot.id).deleteInternal();}}
    boolean exists(){return file.getBaseFile().exists()||new File(file.getBaseFile().getPath()+".bak").exists();}
    private SecretKey key(boolean create)throws Exception{
        KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);
        if(!ks.containsAlias(alias)){
            if(!create||exists())throw new IOException("Missing key");
            KeyGenerator gen=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");
            gen.init(new KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT)
                .setKeySize(256).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setRandomizedEncryptionRequired(true).build());
            gen.generateKey();
        }
        return (SecretKey)ks.getKey(alias,null);
    }
    private void saveInternal(String json)throws Exception{
        byte[] plain=json.getBytes(StandardCharsets.UTF_8);
        if(plain.length>MAX)throw new IOException("Limit");
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.ENCRYPT_MODE,key(true));cipher.updateAAD(aad);
        byte[] iv=cipher.getIV(), encrypted=cipher.doFinal(plain);
        if(iv.length!=12)throw new IOException("IV");
        FileOutputStream out=null;
        try{out=file.startWrite();out.write(aad);out.write(iv);out.write(encrypted);file.finishWrite(out);out=null;}
        finally{if(out!=null)file.failWrite(out);}
        // AtomicFile.finishWrite may log rather than throw on an I/O failure; verify the result.
        if(!json.equals(loadInternal()))throw new IOException("Save verification failed");
    }
    private String loadInternal()throws Exception{
        byte[] bytes;
        try(FileInputStream in=file.openRead();ByteArrayOutputStream out=new ByteArrayOutputStream()){
            byte[] buf=new byte[4096];int n;while((n=in.read(buf))!=-1){if(out.size()+n>MAX+128)throw new IOException("Limit");out.write(buf,0,n);}bytes=out.toByteArray();
        }
        return decryptBytes(bytes);
    }
    String recoverArchive(byte[] bytes)throws Exception{
        synchronized(LOCK){
            String sourceId=AuditArchiveFormat.slotId(bytes);
            // Never create a key during recovery or trust the document name.
            return new AuditVault(directory,sourceId).decryptBytes(bytes);
        }
    }
    private String decryptBytes(byte[] bytes)throws Exception{
        if(bytes.length<aad.length+12+16||bytes.length>MAX+128)throw new IOException("Format");
        for(int i=0;i<aad.length;i++)if(bytes[i]!=aad[i])throw new IOException("Format");
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE,key(false),new GCMParameterSpec(128,bytes,aad.length,12));cipher.updateAAD(aad);
        return new String(cipher.doFinal(bytes,aad.length+12,bytes.length-aad.length-12),StandardCharsets.UTF_8);
    }
    private void deleteInternal()throws Exception{
        // Destroy key before deleting ciphertext; no claim of forensic erasure of RAM or exports.
        KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);ks.deleteEntry(alias);file.delete();
        if(exists())throw new IOException("Delete failed");
    }
}
