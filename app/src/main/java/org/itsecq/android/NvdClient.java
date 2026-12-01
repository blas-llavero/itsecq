// SPDX-License-Identifier: Apache-2.0
package org.itsecq.android;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import javax.net.ssl.HttpsURLConnection;
import org.json.*;

/** Public NVD advisory lookup, not a local vulnerability scanner. */
final class NvdClient {
    private static long lastStart=-1;
    static final class Advisory {
        final String id,description,modified,status,score;
        Advisory(String id,String description,String modified,String status,String score){
            this.id=id;this.description=description;this.modified=modified;this.status=status;this.score=score;
        }
    }
    static final class Result {
        final String cpe,checked;
        final List<Advisory> entries;
        final boolean partial;
        final int total;
        Result(String cpe,List<Advisory> list,int total,boolean partial){
            this.cpe=cpe;entries=Collections.unmodifiableList(new ArrayList<>(list));this.total=total;this.partial=partial;
            checked=java.time.Instant.now().toString();
        }
    }
    // Deliberately limited CPE subset: no escaped characters, wildcards in identity/version,
    // or wildcard patterns. Remaining fields may be ANY (*) or NA (-) or simple literals.
    static boolean valid(String cpe,String version){
        if(cpe==null||version==null||cpe.length()>512||version.isEmpty())return false;
        String[] parts=cpe.split(":",-1);
        if(parts.length!=13||!"cpe".equals(parts[0])||!"2.3".equals(parts[1])||
            !Arrays.asList("a","o","h").contains(parts[2]))return false;
        for(int i=3;i<13;i++){
            if(i>=6&&("*".equals(parts[i])||"-".equals(parts[i])))continue;
            if(!parts[i].matches("[A-Za-z0-9][A-Za-z0-9._-]{0,149}"))return false;
        }
        return version.equals(parts[5]);
    }
    private static String safe(String value,int max){
        value=value.replaceAll("[\\p{Cc}\\p{Cf}]"," ").trim();
        return value.length()>max?value.substring(0,max):value;
    }
    private static synchronized void throttle()throws IOException{
        long now=android.os.SystemClock.elapsedRealtime();
        if(lastStart>=0&&now-lastStart<6000)throw new IOException("RATE");
        lastStart=now;
    }
    private static JSONObject request(String cpe)throws Exception{
        throttle();
        String url="https://services.nvd.nist.gov/rest/json/cves/2.0?cpeName="+URLEncoder.encode(cpe,"UTF-8")+"&isVulnerable&resultsPerPage=100&startIndex=0";
        HttpsURLConnection c=(HttpsURLConnection)new URL(url).openConnection();
        try{
            c.setInstanceFollowRedirects(false);c.setConnectTimeout(12000);c.setReadTimeout(35000);c.setUseCaches(false);
            c.setRequestProperty("Accept","application/json");
            if(c.getResponseCode()!=200)throw new IOException("HTTP");
            try(InputStream in=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
                byte[] buf=new byte[8192];int n;while((n=in.read(buf))!=-1){if(out.size()+n>8*1024*1024)throw new IOException("Limit");out.write(buf,0,n);}
                return new JSONObject(out.toString("UTF-8"));
            }
        }finally{c.disconnect();}
    }
    private static String score(JSONObject cve){
        JSONObject metrics=cve.optJSONObject("metrics");if(metrics==null)return "";
        String[] groups={"cvssMetricV40","cvssMetricV31","cvssMetricV30","cvssMetricV2"};
        for(String group:groups){
            JSONArray arr=metrics.optJSONArray(group);if(arr==null)continue;
            JSONObject chosen=null;
            for(int i=0;i<arr.length();i++){
                JSONObject m=arr.optJSONObject(i);if(m==null)continue;
                JSONObject d=m.optJSONObject("cvssData");if(d==null)continue;
                double n=d.optDouble("baseScore",Double.NaN);if(!Double.isFinite(n)||n<0||n>10)continue;
                if(chosen==null)chosen=m;
                if("nvd@nist.gov".equals(m.optString("source"))&&"Primary".equals(m.optString("type"))){chosen=m;break;}
            }
            if(chosen!=null){
                JSONObject d=chosen.optJSONObject("cvssData");
                return "CVSS "+safe(d.optString("version"),10)+": "+d.optDouble("baseScore")+
                    " | "+safe(chosen.optString("source"),100)+" | "+safe(chosen.optString("type"),30);
            }
        }
        return "";
    }
    static Result query(String cpe,String version)throws Exception{
        if(!valid(cpe,version))throw new IOException("CPE");
        JSONObject response=request(cpe);
        int total=response.getInt("totalResults"),start=response.getInt("startIndex");
        JSONArray rows=response.getJSONArray("vulnerabilities");
        if(total<0||start!=0||rows.length()>100||rows.length()>total||(total>0&&rows.length()==0))throw new IOException("Schema");
        ArrayList<Advisory> list=new ArrayList<>();Set<String> seen=new HashSet<>();
        for(int i=0;i<rows.length();i++){
            JSONObject cve=rows.getJSONObject(i).getJSONObject("cve");
            String id=cve.getString("id"),status=cve.optString("vulnStatus");
            if(!id.matches("CVE-[0-9]{4}-[0-9]{4,}"))throw new IOException("ID");
            if("Rejected".equalsIgnoreCase(status)||!seen.add(id))continue;
            String desc="";JSONArray descriptions=cve.optJSONArray("descriptions");
            if(descriptions!=null)for(int k=0;k<descriptions.length();k++){
                JSONObject d=descriptions.optJSONObject(k);
                if(d!=null&&"en".equals(d.optString("lang"))){desc=safe(d.optString("value"),400);break;}
            }
            list.add(new Advisory(id,desc,safe(cve.optString("lastModified"),40),safe(status,60),score(cve)));
        }
        return new Result(cpe,list,total,total>rows.length());
    }
}
