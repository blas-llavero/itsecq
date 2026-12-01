// SPDX-License-Identifier: Apache-2.0
package org.itsecq.android;

import java.io.*;
import java.nio.*;
import java.nio.charset.*;
import java.security.MessageDigest;
import java.util.*;
import org.json.*;

/** Offline parser. Treat every imported claim as unverified. Never follows links. */
final class EvidenceImport {
    static final int MAX_BYTES=256*1024, MAX_FINDINGS=100;
    static final String[] SEVERITIES={"unknown","critical","high","medium","low","informational"};
    static final class Finding {
        final String asset, title, sourceSeverity, reference;
        int severity, review, remediation;
        String assetId="", action="", responsible="", due="", retest="";
        Finding(String asset,String title,String sourceSeverity,String reference,int severity){
            this.asset=asset;this.title=title;this.sourceSeverity=sourceSeverity;this.reference=reference;this.severity=severity;
        }
    }
    static final class Batch {
        final String format,sha256,source;
        final List<Finding> findings;
        Batch(String format,String sha256,String source,List<Finding> findings){this.format=format;this.sha256=sha256;this.source=source;this.findings=findings;}
    }
    static Batch parse(InputStream input)throws Exception{
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        byte[] buf=new byte[4096];int n;
        while((n=input.read(buf))!=-1){if(out.size()+n>MAX_BYTES)throw new IOException("Size limit");out.write(buf,0,n);}
        byte[] bytes=out.toByteArray();
        String json=StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString();
        if(json.startsWith("\uFEFF"))json=json.substring(1);
        // Limit nesting before the platform JSON parser to avoid pathological recursion.
        int depth=0;boolean quoted=false,escaped=false;
        for(int i=0;i<json.length();i++){
            char ch=json.charAt(i);
            if(quoted){if(escaped)escaped=false;else if(ch=='\\')escaped=true;else if(ch=='"')quoted=false;}
            else if(ch=='"')quoted=true;
            else if(ch=='{'||ch=='['){if(++depth>24)throw new IOException("Nesting limit");}
            else if(ch=='}'||ch==']'){if(--depth<0)throw new IOException("Invalid JSON");}
            else if(ch=='\''||ch=='#'||ch=='/')throw new IOException("Invalid JSON");
        }
        if(depth!=0||quoted)throw new IOException("Invalid JSON");
        JSONTokener tok=new JSONTokener(json);Object obj=tok.nextValue();if(!(obj instanceof JSONObject)||tok.nextClean()!=0)throw new IOException("Invalid document");
        JSONObject root=(JSONObject)obj;List<Finding> list=new ArrayList<>();String format,source;
        if("itsecq-evidence-v1".equals(root.optString("format"))){
            format="ITSECQ JSON v1";source=field(root,"source",100,true);
            JSONArray rows=root.getJSONArray("findings");
            if(rows.length()>MAX_FINDINGS)throw new IOException("Finding limit");
            for(int i=0;i<rows.length();i++){
                JSONObject row=rows.getJSONObject(i);
                String sev=field(row,"severity",20,true);
                int rating=Arrays.asList(SEVERITIES).indexOf(sev);
                if(rating<0)throw new IOException("Invalid severity");
                list.add(new Finding(field(row,"asset",120,true),field(row,"title",200,true),sev,field(row,"reference",160,false),rating));
            }
        }else if("2.1.0".equals(root.optString("version"))&&root.has("runs")){
            format="SARIF 2.1.0";source="SARIF";
            JSONArray runs=root.getJSONArray("runs");
            for(int i=0;i<runs.length();i++){
                JSONObject run=runs.getJSONObject(i),tool=run.getJSONObject("tool").getJSONObject("driver");
                String name=field(tool,"name",100,true);
                JSONArray results=run.optJSONArray("results");if(results==null)continue;
                if(results.length()>MAX_FINDINGS-list.size())throw new IOException("Finding limit");
                for(int k=0;k<results.length();k++){
                    JSONObject r=results.getJSONObject(k);
                    String rule=field(r,"ruleId",100,false);
                    JSONObject message=r.getJSONObject("message");String title=field(message,"text",200,false);
                    if(title.isEmpty())title=rule;
                    if(title.isEmpty())throw new IOException("Missing finding title");
                    // SARIF diagnostic level is not a cybersecurity risk rating.
                    String level=field(r,"level",20,false);
                    if(!Arrays.asList("","none","note","warning","error").contains(level))throw new IOException("Invalid diagnostic level");
                    String asset="";
                    JSONArray locs=r.optJSONArray("locations");
                    if(locs!=null&&locs.length()>0){
                        JSONObject phys=locs.getJSONObject(0).optJSONObject("physicalLocation");
                        if(phys!=null){JSONObject artifact=phys.optJSONObject("artifactLocation");if(artifact!=null)asset=field(artifact,"uri",120,false);}
                    }
                    list.add(new Finding(asset,title,level,name+(rule.isEmpty()?"":" / "+rule),0));
                }
            }
        }else throw new IOException("Unsupported format");
        byte[] hash=MessageDigest.getInstance("SHA-256").digest(bytes);
        StringBuilder hex=new StringBuilder();for(byte b:hash)hex.append(String.format(Locale.ROOT,"%02x",b&255));
        return new Batch(format,hex.toString(),source,list);
    }
    private static String field(JSONObject obj,String key,int limit,boolean required)throws Exception{
        Object value=obj.opt(key);
        if(value==null||value==JSONObject.NULL){if(required)throw new IOException("Missing field");return "";}
        if(!(value instanceof String))throw new IOException("Invalid field");
        String raw=(String)value;
        String cleaned=raw.replaceAll("[\\p{Cc}\\p{Cf}]"," ").trim();
        if(required&&cleaned.isEmpty())throw new IOException("Missing field");
        return cleaned.length()>limit?cleaned.substring(0,limit):cleaned;
    }
}
