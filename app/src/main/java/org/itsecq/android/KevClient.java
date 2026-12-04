// SPDX-License-Identifier: Apache-2.0
package org.itsecq.android;

import java.io.*;
import java.net.URL;
import java.util.*;
import javax.net.ssl.HttpsURLConnection;
import org.json.*;

/** Fetch the public CISA-maintained catalog mirror once, without sending inventory data. */
final class KevClient {
    static final String SOURCE="https://raw.githubusercontent.com/cisagov/kev-data/develop/known_exploited_vulnerabilities.json";
    static final class Entry {
        final String id,added,due,action;
        final boolean ransomware;
        Entry(String id,String added,String due,String action,boolean ransomware){
            this.id=id;this.added=added;this.due=due;this.action=action;this.ransomware=ransomware;
        }
    }
    static final class Catalog {
        final String version,released,checked;
        final Map<String,Entry> entries;
        Catalog(String version,String released,Map<String,Entry> entries){
            this.version=version;this.released=released;checked=java.time.Instant.now().toString();
            this.entries=Collections.unmodifiableMap(new LinkedHashMap<>(entries));
        }
    }
    static boolean cve(String id){return id!=null&&id.matches("CVE-[0-9]{4}-[0-9]{4,19}");}
    static Set<String> matches(Catalog catalog,Collection<String> ids){
        Set<String> out=new TreeSet<>();
        if(catalog!=null)for(String id:ids)if(cve(id)&&catalog.entries.containsKey(id))out.add(id);
        return out;
    }
    private static String safe(String value,int max){
        value=value.replaceAll("[\\p{Cc}\\p{Cf}]"," ").trim();
        return value.length()>max?value.substring(0,max):value;
    }
    static Catalog parse(JSONObject root)throws Exception{
        String version=root.getString("catalogVersion"),released=root.getString("dateReleased");
        if(!version.matches("[0-9]{4}\\.[0-9]{1,2}\\.[0-9]{1,2}")||released.length()>64)throw new IOException("Metadata");
        java.time.OffsetDateTime.parse(released);
        JSONArray rows=root.getJSONArray("vulnerabilities");int count=root.getInt("count");
        if(count<1||count>20000||count!=rows.length())throw new IOException("Count");
        Map<String,Entry> map=new LinkedHashMap<>();
        for(int i=0;i<rows.length();i++){
            JSONObject row=rows.getJSONObject(i);
            String id=row.getString("cveID"),added=row.getString("dateAdded"),due=row.getString("dueDate");
            if(!cve(id)||map.containsKey(id)||!added.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}")||!due.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}"))throw new IOException("Entry");
            java.time.LocalDate.parse(added);java.time.LocalDate.parse(due);
            String action=safe(row.getString("requiredAction"),800);
            if(action.isEmpty())throw new IOException("Action");
            map.put(id,new Entry(id,added,due,action,"Known".equals(row.optString("knownRansomwareCampaignUse"))));
        }
        return new Catalog(version,released,map);
    }
    static Catalog query()throws Exception{
        HttpsURLConnection c=(HttpsURLConnection)new URL(SOURCE).openConnection();
        try{
            c.setInstanceFollowRedirects(false);c.setConnectTimeout(12000);c.setReadTimeout(35000);c.setUseCaches(false);
            if(c.getResponseCode()!=200)throw new IOException("HTTP");
            try(InputStream in=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
                byte[] buf=new byte[8192];int n;while((n=in.read(buf))!=-1){
                    if(Thread.currentThread().isInterrupted()||out.size()+n>16*1024*1024)throw new IOException("Limit");
                    out.write(buf,0,n);
                }
                return parse(new JSONObject(out.toString("UTF-8")));
            }
        }finally{c.disconnect();}
    }
}
