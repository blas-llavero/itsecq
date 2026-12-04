// SPDX-License-Identifier: Apache-2.0
package org.itsecq.android;

import java.io.*;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.*;
import javax.net.ssl.HttpsURLConnection;
import org.json.*;
import org.xmlpull.v1.XmlPullParser;

/** Public advisory summaries, not product applicability or installed patch checks. */
final class VendorFeed {
    static final String[] NAMES={"Microsoft MSRC","Ubuntu USN","Debian DSA"};
    static final String[] SOURCES={"https://api.msrc.microsoft.com/cvrf/v3.0/updates","https://ubuntu.com/security/notices/rss.xml","https://www.debian.org/security/dsa"};
    static final String[] PAGES={"https://msrc.microsoft.com/update-guide","https://ubuntu.com/security/notices","https://www.debian.org/security/"};
    static final int LIMIT=4*1024*1024,MAX_ENTRIES=30;
    static final class Notice {
        final String title,date,id;
        Notice(String title,String date,String id){this.title=title;this.date=date;this.id=id;}
    }
    static final class Feed {
        final int source;
        final String checked;
        final List<Notice> notices;
        final boolean partial;
        Feed(int source,List<Notice> notices,boolean partial){
            this.source=source;this.checked=java.time.Instant.now().toString();
            this.notices=Collections.unmodifiableList(new ArrayList<>(notices));this.partial=partial;
        }
    }
    private static String safe(String value,int max){
        value=value.replaceAll("[\\p{Cc}\\p{Cf}]"," ").trim();
        return value.length()>max?value.substring(0,max):value;
    }
    static Feed query(int source)throws Exception{
        if(source<0||source>=SOURCES.length)throw new IOException("Source");
        HttpsURLConnection c=(HttpsURLConnection)new URL(SOURCES[source]).openConnection();
        try{
            c.setInstanceFollowRedirects(false);c.setConnectTimeout(12000);c.setReadTimeout(35000);c.setUseCaches(false);
            c.setRequestProperty("Accept",source==0?"application/json":"application/rss+xml, application/xml, text/xml");
            if(c.getResponseCode()!=200)throw new IOException("HTTP");
            try(InputStream in=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
                byte[] buf=new byte[8192];int n;while((n=in.read(buf))!=-1){
                    if(Thread.currentThread().isInterrupted()||out.size()+n>LIMIT)throw new IOException("Limit");
                    out.write(buf,0,n);
                }
                return source==0?parseMicrosoft(out.toByteArray()):parseRss(source,out.toByteArray());
            }
        }finally{c.disconnect();}
    }
    private static String get(JSONObject row,String upper,String lower){
        return row.optString(upper,row.optString(lower,""));
    }
    static Feed parseMicrosoft(byte[] bytes)throws Exception{
        if(bytes.length==0||bytes.length>LIMIT)throw new IOException("Size");
        JSONObject root=new JSONObject(new String(bytes,StandardCharsets.UTF_8));
        JSONArray rows=root.getJSONArray("value");
        if(rows.length()==0||rows.length()>10000)throw new IOException("Count");
        List<Notice> list=new ArrayList<>();Set<String> seen=new HashSet<>();
        for(int i=0;i<rows.length();i++){
            JSONObject row=rows.getJSONObject(i);
            String id=safe(get(row,"ID","id"),80),title=safe(get(row,"DocumentTitle","documentTitle"),300);
            String date=safe(get(row,"CurrentReleaseDate","currentReleaseDate"),80);
            if(id.isEmpty()||title.isEmpty()||date.isEmpty()||!seen.add(id))throw new IOException("Record");
            java.time.OffsetDateTime.parse(date);
            list.add(new Notice(title,date,id));
        }
        list.sort((a,b)->java.time.OffsetDateTime.parse(b.date).compareTo(java.time.OffsetDateTime.parse(a.date)));
        boolean partial=list.size()>MAX_ENTRIES||root.has("@odata.nextLink");
        return new Feed(0,list.subList(0,Math.min(list.size(),MAX_ENTRIES)),partial);
    }
    static Feed parseRss(int source,byte[] bytes)throws Exception{
        if(source<1||source>2||bytes.length==0||bytes.length>LIMIT)throw new IOException("Size");
        XmlPullParser x=android.util.Xml.newPullParser();
        x.setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL,false);
        x.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES,true);
        x.setInput(new ByteArrayInputStream(bytes),null);
        List<Notice> list=new ArrayList<>();Set<String> seen=new HashSet<>();
        int itemDepth=0,fieldDepth=0,field=0,events=0,total=0;
        String title="",date="";StringBuilder text=null;boolean root=false;
        for(int event=x.nextToken();event!=XmlPullParser.END_DOCUMENT;event=x.nextToken()){
            int depth=x.getDepth();
            if(++events>200000||depth>32||Thread.currentThread().isInterrupted()||event==XmlPullParser.DOCDECL||event==XmlPullParser.ENTITY_REF)throw new IOException("XML");
            if(event==XmlPullParser.START_TAG){
                String name=x.getName();
                if(depth==1){if(root||!("rss".equals(name)||"RDF".equals(name)))throw new IOException("Root");root=true;}
                if(itemDepth==0&&"item".equals(name)){itemDepth=depth;title="";date="";}
                else if(itemDepth>0&&depth==itemDepth+1){
                    if("title".equals(name))field=1;
                    else if("pubDate".equals(name)||"date".equals(name))field=2;
                    if(field!=0){fieldDepth=depth;text=new StringBuilder();}
                }else if(field!=0)throw new IOException("Nested field");
            }else if(field!=0&&(event==XmlPullParser.TEXT||event==XmlPullParser.CDSECT||event==XmlPullParser.IGNORABLE_WHITESPACE)){
                String v=x.getText();if(v==null||text.length()+v.length()>4096)throw new IOException("Field");text.append(v);
            }else if(event==XmlPullParser.END_TAG){
                if(field!=0&&depth==fieldDepth){
                    if(field==1)title=safe(text.toString(),300);else date=safe(text.toString(),100);
                    field=0;text=null;
                }
                if(itemDepth>0&&depth==itemDepth){
                    if(title.isEmpty())throw new IOException("Title");
                    total++;
                    if(seen.add(title)&&list.size()<MAX_ENTRIES)list.add(new Notice(title,date,""));
                    itemDepth=0;
                }
            }
        }
        if(!root||list.isEmpty())throw new IOException("Empty");
        return new Feed(source,list,total>list.size());
    }
}
