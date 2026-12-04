// SPDX-License-Identifier: Apache-2.0
package org.itsecq.android;
import java.io.*;
import java.nio.*;
import java.nio.charset.*;
import java.security.MessageDigest;
import java.util.*;
import org.json.*;

/** Local bounded CycloneDX JSON inventory import. No URI resolution or network. */
final class SbomImport {
    static final int MAX_BYTES=4*1024*1024,MAX_COMPONENTS=2000;
    static final class Row {
        final int index;
        final String product,version,cpe;
        final SbomCoordinates.Mapping mapping;
        Row(int index,String product,String version,String cpe,SbomCoordinates.Mapping mapping){
            this.index=index;this.product=product;this.version=version;this.cpe=cpe;this.mapping=mapping;
        }
    }
    static final class Batch {
        final String hash,spec;
        final int total,skipped,unmapped;
        final List<Row> rows;
        Batch(String hash,String spec,int total,int skipped,int unmapped,List<Row> rows){
            this.hash=hash;this.spec=spec;this.total=total;this.skipped=skipped;this.unmapped=unmapped;
            this.rows=Collections.unmodifiableList(new ArrayList<>(rows));
        }
    }
    private static String field(JSONObject row,String key,int max){
        Object o=row.opt(key);if(!(o instanceof String))return "";
        String s=((String)o).trim();
        return s.length()>max||s.matches("(?s).*[\\p{Cc}\\p{Cf}].*")?"":s;
    }
    private static void depth(String s)throws IOException{
        int d=0;boolean quoted=false,escape=false;
        for(int i=0;i<s.length();i++){
            char c=s.charAt(i);
            if(quoted){if(escape)escape=false;else if(c=='\\')escape=true;else if(c=='"')quoted=false;continue;}
            if(c=='"'){quoted=true;continue;}
            // Reject permissive non-JSON comments and single-quoted strings outside strings.
            if(c=='\''||c=='/'||c=='#')throw new IOException("JSON");
            if(c=='{'||c=='['){if(++d>40)throw new IOException("Depth");}
            else if(c=='}'||c==']'){if(--d<0)throw new IOException("Depth");}
        }
        if(d!=0||quoted)throw new IOException("JSON");
    }
    static Batch parse(InputStream input)throws Exception{
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        byte[] buffer=new byte[8192];int n;
        while((n=input.read(buffer))!=-1){
            if(Thread.currentThread().isInterrupted()||out.size()+n>MAX_BYTES)throw new IOException("Size");
            out.write(buffer,0,n);
        }
        byte[] bytes=out.toByteArray();
        String json=StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString();
        depth(json);
        JSONTokener tok=new JSONTokener(json);
        Object value=tok.nextValue();if(!(value instanceof JSONObject)||tok.nextClean()!=0)throw new IOException("JSON");
        JSONObject root=(JSONObject)value;
        String spec=root.getString("specVersion");
        if(!"CycloneDX".equals(root.getString("bomFormat"))||!spec.matches("1\\.[4567]"))throw new IOException("Format");
        JSONArray components=root.getJSONArray("components");
        if(components.length()>MAX_COMPONENTS)throw new IOException("Count");
        StringBuilder hash=new StringBuilder();for(byte b:MessageDigest.getInstance("SHA-256").digest(bytes))hash.append(String.format(Locale.ROOT,"%02x",b&255));
        List<Row> rows=new ArrayList<>();int skipped=0,unmapped=0;
        for(int i=0;i<components.length();i++){
            JSONObject row=components.getJSONObject(i);
            String type=field(row,"type",40);
            if(!Arrays.asList("application","library","framework","operating-system","container","device","firmware","platform").contains(type)){skipped++;continue;}
            String name=field(row,"name",100),version=field(row,"version",80);
            if(name.isEmpty()){skipped++;continue;}
            SbomCoordinates.Mapping map=SbomCoordinates.parse(field(row,"purl",512),version);
            if(map!=null&&!OsvClient.valid(map.ecosystem,map.pkg,version))map=null;
            String cpe=field(row,"cpe",512);
            if(!NvdClient.valid(cpe,version))cpe="";
            if(map==null&&cpe.isEmpty())unmapped++;
            rows.add(new Row(i,name,version,cpe,map));
        }
        return new Batch(hash.toString(),spec,components.length(),skipped,unmapped,rows);
    }
}
