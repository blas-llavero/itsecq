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
    /** Validate strict JSON grammar and duplicate keys before platform parsing. */
    private static final class StrictJson {
        final String text;
        int pos;
        StrictJson(String text){this.text=text;}
        IOException invalid(){return new IOException("Invalid SBOM JSON");}
        void whitespace(){
            while(pos<text.length()&&" \t\r\n".indexOf(text.charAt(pos))>=0)pos++;
        }
        boolean take(char ch){whitespace();if(pos<text.length()&&text.charAt(pos)==ch){pos++;return true;}return false;}
        void expect(char ch)throws IOException{if(!take(ch))throw invalid();}
        String string()throws IOException{
            expect('"');StringBuilder out=new StringBuilder();
            while(pos<text.length()){
                char ch=text.charAt(pos++);
                if(ch=='"')return out.toString();
                if(ch<32)throw invalid();
                if(ch=='\\'){
                    if(pos>=text.length())throw invalid();
                    ch=text.charAt(pos++);
                    switch(ch){
                        case '"':case '\\':case '/':break;
                        case 'b':ch='\b';break;
                        case 'f':ch='\f';break;
                        case 'n':ch='\n';break;
                        case 'r':ch='\r';break;
                        case 't':ch='\t';break;
                        case 'u':
                            int code=0;
                            for(int i=0;i<4;i++){
                                if(pos>=text.length())throw invalid();
                                char hex=text.charAt(pos++);
                                int digit="0123456789abcdef".indexOf(Character.toLowerCase(hex));
                                if(hex>127||digit<0)throw invalid();
                                code=code*16+digit;
                            }
                            ch=(char)code;break;
                        default:throw invalid();
                    }
                }
                out.append(ch);
            }
            throw invalid();
        }
        boolean digit(){return pos<text.length()&&text.charAt(pos)>='0'&&text.charAt(pos)<='9';}
        void number()throws IOException{
            int start=pos;
            if(pos<text.length()&&text.charAt(pos)=='-')pos++;
            if(!digit())throw invalid();
            if(text.charAt(pos)=='0')pos++;else while(digit())pos++;
            if(pos<text.length()&&text.charAt(pos)=='.'){
                pos++;if(!digit())throw invalid();while(digit())pos++;
            }
            if(pos<text.length()&&(text.charAt(pos)=='e'||text.charAt(pos)=='E')){
                pos++;if(pos<text.length()&&(text.charAt(pos)=='+'||text.charAt(pos)=='-'))pos++;
                if(!digit())throw invalid();while(digit())pos++;
            }
            if(pos-start>1000)throw invalid();
        }
        void value(int depth)throws IOException{
            if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
            whitespace();if(pos>=text.length()||depth>40)throw invalid();
            char ch=text.charAt(pos);
            if(ch=='{'){
                pos++;Set<String> keys=new HashSet<>();
                if(take('}'))return;
                do{if(!keys.add(string()))throw invalid();expect(':');value(depth+1);}while(take(','));
                expect('}');
            }else if(ch=='['){
                pos++;if(take(']'))return;
                do{value(depth+1);}while(take(','));
                expect(']');
            }else if(ch=='"')string();
            else if(ch=='t'||ch=='f'||ch=='n'){
                String literal=ch=='t'?"true":ch=='f'?"false":"null";
                if(!text.startsWith(literal,pos))throw invalid();pos+=literal.length();
            }else number();
        }
        void validate()throws IOException{value(0);whitespace();if(pos!=text.length())throw invalid();}
    }
    static Batch parse(InputStream input)throws Exception{
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        byte[] buffer=new byte[8192];int n;
        while(true){
            if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
            n=input.read(buffer);
            if(n==-1)break;
            if(Thread.currentThread().isInterrupted()||n==0||out.size()+n>MAX_BYTES)throw new IOException("Size");
            out.write(buffer,0,n);
        }
        byte[] bytes=out.toByteArray();
        String json=StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString();
        new StrictJson(json).validate();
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
