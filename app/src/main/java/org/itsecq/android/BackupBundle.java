// SPDX-License-Identifier: Apache-2.0
package org.itsecq.android;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Bounded, versioned binary framing inside the authenticated portable bundle. */
final class BackupBundle {
    static final int MAX_AUDITS=20, MAX_CONFIG=4096, MAX_TOTAL=PortableAudit.MAX_BUNDLE_PLAIN;
    final String config;
    final List<String> audits;
    BackupBundle(String config,List<String> audits){
        this.config=config;this.audits=Collections.unmodifiableList(new ArrayList<>(audits));
    }
    static byte[] encode(String config,List<String> audits)throws IOException{
        if(audits.size()>MAX_AUDITS)throw new IOException("Count");
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        try(DataOutputStream out=new DataOutputStream(bytes)){
            out.writeInt(1);out.writeInt(audits.size());
            field(out,bytes,config,MAX_CONFIG);
            for(String audit:audits)field(out,bytes,audit,PortableAudit.MAX_PLAIN);
        }
        return bytes.toByteArray();
    }
    private static void field(DataOutputStream out,ByteArrayOutputStream bytes,String value,int max)throws IOException{
        byte[] data=value.getBytes(StandardCharsets.UTF_8);
        try{
            if(data.length<1||data.length>max||bytes.size()+4L+data.length>MAX_TOTAL)throw new IOException("Size");
            out.writeInt(data.length);out.write(data);
        }finally{Arrays.fill(data,(byte)0);}
    }
    static BackupBundle decode(byte[] plain)throws IOException{
        if(plain==null||plain.length>MAX_TOTAL)throw new IOException("Size");
        try(DataInputStream in=new DataInputStream(new ByteArrayInputStream(plain))){
            if(in.readInt()!=1)throw new IOException("Version");
            int count=in.readInt();if(count<0||count>MAX_AUDITS)throw new IOException("Count");
            String config=field(in,MAX_CONFIG);List<String> audits=new ArrayList<>();
            for(int i=0;i<count;i++)audits.add(field(in,PortableAudit.MAX_PLAIN));
            if(in.read()!=-1)throw new IOException("Trailing data");
            return new BackupBundle(config,audits);
        }
    }
    private static String field(DataInputStream in,int max)throws IOException{
        int size=in.readInt();if(size<1||size>max||size>in.available())throw new IOException("Size");
        byte[] data=new byte[size];
        try{in.readFully(data);return StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(data)).toString();}
        finally{Arrays.fill(data,(byte)0);}
    }
    static byte[] read(InputStream input)throws IOException{
        if(input==null)throw new IOException("Input");
        ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] b=new byte[8192];int n;
        while((n=input.read(b))!=-1){if(n==0||Thread.currentThread().isInterrupted()||out.size()+n>PortableAudit.MAX_BUNDLE_BYTES)throw new IOException("Limit");out.write(b,0,n);}
        return out.toByteArray();
    }
}
