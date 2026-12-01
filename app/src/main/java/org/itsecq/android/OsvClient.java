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
        final String id,aliases,summary,modified;
        Advisory(String id,String aliases,String summary,String modified){this.id=id;this.aliases=aliases;this.summary=summary;this.modified=modified;}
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
            if(c.getResponseCode()!=200)throw new IOException("HTTP");
            try(InputStream in=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
                byte[] buf=new byte[8192];int n;while((n=in.read(buf))!=-1){if(out.size()+n>2*1024*1024)throw new IOException("Limit");out.write(buf,0,n);}
                return new JSONObject(out.toString("UTF-8"));
            }
        }finally{c.disconnect();}
    }
    static Result query(String eco,String pkg,String version)throws Exception{
        if(!valid(eco,pkg,version))throw new IOException("Invalid coordinates");
        List<Advisory> found=new ArrayList<>();Set<String> seen=new HashSet<>(),tokens=new HashSet<>();
        String token="";boolean partial=false;
        for(int page=0;page<3;page++){
            if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
            JSONObject body=new JSONObject().put("package",new JSONObject().put("ecosystem",eco).put("name",pkg)).put("version",version);
            if(!token.isEmpty())body.put("page_token",token);
            JSONObject response=request(body);
            if(response.has("error"))throw new IOException("API error");
            JSONArray rows=response.optJSONArray("vulns");
            if(response.has("vulns")&&rows==null)throw new IOException("Schema");
            if(rows!=null)for(int i=0;i<rows.length();i++){
                JSONObject row=rows.getJSONObject(i);
                if(!row.optString("withdrawn","").isEmpty()&&!row.isNull("withdrawn"))continue;
                String id=row.getString("id");if(!id.matches("[A-Za-z0-9][A-Za-z0-9._-]{0,119}"))throw new IOException("ID");
                if(!seen.add(id))continue;
                if(found.size()>=MAX_RESULTS){partial=true;break;}
                JSONArray aliases=row.optJSONArray("aliases");StringBuilder cv=new StringBuilder();
                if(aliases!=null)for(int k=0;k<Math.min(aliases.length(),100);k++){
                    String alias=aliases.optString(k);if(alias.matches("CVE-[0-9]{4}-[0-9]{4,}")){if(cv.length()>0)cv.append(", ");cv.append(alias);if(cv.length()>500)break;}
                }
                found.add(new Advisory(id,cv.toString(),safe(row.optString("summary"),300),safe(row.optString("modified"),40)));
            }
            token=response.optString("next_page_token","");
            if(partial||token.isEmpty())return new Result(eco,pkg,version,found,partial);
            if(token.length()>8192||!tokens.add(token))throw new IOException("Pagination");
        }
        return new Result(eco,pkg,version,found,true);
    }
}
