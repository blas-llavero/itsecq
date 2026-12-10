// SPDX-License-Identifier: Apache-2.0
package org.itsecq.android;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import javax.net.ssl.HttpsURLConnection;
import org.json.*;

/** Read-only, exact package/version lookup; no target scanning or credentials. */
final class OsvClient {
    static final String[] ECOSYSTEMS={"PyPI","npm","Maven","Go","NuGet","crates.io","Packagist","RubyGems"};
    static final int MAX_RESULTS=100;
    static final class Advisory {
        final String id,aliases,summary,modified,fixed;
        Advisory(String id,String aliases,String summary,String modified,String fixed){this.id=id;this.aliases=aliases;this.summary=summary;this.modified=modified;this.fixed=fixed;}
    }
    static final class Result {
        final String ecosystem,pkg,version,checked;
        final List<Advisory> entries;
        final boolean partial;
        Result(String ecosystem,String pkg,String version,List<Advisory> entries,boolean partial){
            this.ecosystem=ecosystem;this.pkg=pkg;this.version=version;this.entries=Collections.unmodifiableList(new ArrayList<>(entries));this.partial=partial;
            checked=java.time.Instant.now().toString();
        }
    }
    static boolean valid(String eco,String pkg,String ver){
        return Arrays.asList(ECOSYSTEMS).contains(eco)&&pkg.length()<=150&&ver.length()<=80
            &&pkg.matches("[A-Za-z0-9@][A-Za-z0-9@._:/+~-]*")&&ver.matches("[A-Za-z0-9][A-Za-z0-9._:+~-]*");
    }
    private static String safe(String s,int max){
        s=s.replaceAll("[\\p{Cc}\\p{Cf}]"," ").trim();return s.length()>max?s.substring(0,max):s;
    }
    private static JSONObject request(JSONObject payload)throws Exception{
        HttpsURLConnection c=(HttpsURLConnection)new URL("https://api.osv.dev/v1/query").openConnection();
        try{
            c.setInstanceFollowRedirects(false);c.setConnectTimeout(12000);c.setReadTimeout(35000);
            c.setUseCaches(false);c.setRequestMethod("POST");c.setDoOutput(true);
            c.setRequestProperty("Content-Type","application/json");c.setRequestProperty("Accept","application/json");
            byte[] data=payload.toString().getBytes(StandardCharsets.UTF_8);c.setFixedLengthStreamingMode(data.length);
            try(OutputStream out=c.getOutputStream()){out.write(data);}
            SourceQuality.requireSuccess(c.getResponseCode());
            try(InputStream in=c.getInputStream()){return SourcePayload.readObject(in,2*1024*1024);}
        }finally{c.disconnect();}
    }
    // Report explicit fixed events only for the exact affected package, without
    // guessing which release branch applies or assuming the fix is sufficient.
    private static String fixedHints(JSONObject row,String eco,String pkg){
        JSONArray affected=row.optJSONArray("affected");Set<String> versions=new LinkedHashSet<>();
        if(affected!=null)for(int i=0;i<Math.min(affected.length(),100);i++){
            JSONObject a=affected.optJSONObject(i);if(a==null)continue;
            JSONObject p=a.optJSONObject("package");if(p==null||!eco.equals(p.optString("ecosystem"))||!pkg.equals(p.optString("name")))continue;
            JSONArray ranges=a.optJSONArray("ranges");if(ranges==null)continue;
            for(int j=0;j<Math.min(ranges.length(),100);j++){
                JSONObject r=ranges.optJSONObject(j);if(r==null||!Arrays.asList("SEMVER","ECOSYSTEM").contains(r.optString("type")))continue;
                JSONArray events=r.optJSONArray("events");if(events==null)continue;
                for(int k=0;k<Math.min(events.length(),100);k++){
                    JSONObject e=events.optJSONObject(k);if(e==null)continue;String f=e.optString("fixed");
                    if(f.matches("[A-Za-z0-9][A-Za-z0-9._:+!~-]{0,79}"))versions.add(f);
                    if(versions.size()>=8)return String.join(", ",versions)+" …";
                }
            }
        }
        return String.join(", ",versions);
    }
    interface PageFetcher {JSONObject fetch(JSONObject payload)throws Exception;}
    static Result query(String eco,String pkg,String version)throws Exception{
        return query(eco,pkg,version,OsvClient::request);
    }
    static Result query(String eco,String pkg,String version,PageFetcher fetcher)throws Exception{
        if(!valid(eco,pkg,version))throw new IOException("Invalid coordinates");
        List<Advisory> found=new ArrayList<>();Set<String> seen=new HashSet<>(),tokens=new HashSet<>();
        String token="";boolean partial=false,duplicate=false;
        for(int page=0;page<3;page++){
            if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
            JSONObject body=new JSONObject().put("package",new JSONObject().put("ecosystem",eco).put("name",pkg)).put("version",version);
            if(!token.isEmpty())body.put("page_token",token);
            JSONObject response=fetcher.fetch(body);
            if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
            JSONArray rows=response.optJSONArray("vulns");
            SourceQuality.osvEnvelope(response.length(),response.has("vulns"),rows!=null,response.has("next_page_token"),
                response.opt("next_page_token") instanceof String,response.has("error")||response.has("code")||response.has("message"));
            if(rows!=null)for(int i=0;i<rows.length();i++){
                JSONObject row=rows.getJSONObject(i);
                Object rawId=row.opt("id");if(!(rawId instanceof String))throw new IOException("ID");
                String id=(String)rawId;if(!id.matches("[A-Za-z0-9][A-Za-z0-9._-]{0,119}"))throw new IOException("ID");
                if(!seen.add(id)){duplicate=true;continue;}
                Object withdrawn=row.opt("withdrawn");
                if(withdrawn!=null&&withdrawn!=JSONObject.NULL){
                    if(!(withdrawn instanceof String))throw new IOException("Withdrawal");
                    if(!((String)withdrawn).isEmpty())continue;
                }
                if(found.size()>=MAX_RESULTS){partial=true;break;}
                JSONArray aliases=row.optJSONArray("aliases");StringBuilder cv=new StringBuilder();
                if(aliases!=null)for(int k=0;k<Math.min(aliases.length(),100);k++){
                    String alias=aliases.optString(k);if(alias.matches("CVE-[0-9]{4}-[0-9]{4,19}")){if(cv.length()>0)cv.append(", ");cv.append(alias);if(cv.length()>500)break;}
                }
                found.add(new Advisory(id,cv.toString(),safe(row.optString("summary"),300),safe(row.optString("modified"),40),fixedHints(row,eco,pkg)));
            }
            token=response.optString("next_page_token","");
            SourceQuality.nextToken(token,tokens);
            if(partial||token.isEmpty())return new Result(eco,pkg,version,found,partial||duplicate);
        }
        return new Result(eco,pkg,version,found,true);
    }
}
