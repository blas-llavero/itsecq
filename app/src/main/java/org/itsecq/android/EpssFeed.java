// SPDX-License-Identifier: Apache-2.0
package org.itsecq.android;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.GZIPInputStream;
import javax.net.ssl.HttpsURLConnection;

/** FIRST public bulk feed; inventory and candidate IDs stay on the device. */
final class EpssFeed {
    static final String SOURCE="https://epss.empiricalsecurity.com/epss_scores-current.csv.gz";
    private static final int COMPRESSED=16*1024*1024,EXPANDED=64*1024*1024,MAX_ROWS=2000000;
    static final class Score {
        final double probability,percentile;
        Score(double probability,double percentile){this.probability=probability;this.percentile=percentile;}
    }
    static final class Feed {
        private final byte[] bytes;
        final String model,date,checked;
        final int count;
        Feed(byte[] bytes,String model,String date,int count){
            this.bytes=bytes;this.model=model;this.date=date;this.count=count;checked=java.time.Instant.now().toString();
        }
        Map<String,Score> lookup(Set<String> ids)throws IOException{return scan(bytes,ids).scores;}
    }
    private static final class Scan {
        String model,date;int count;
        final Map<String,Score> scores=new HashMap<>();
    }
    // A hard decompressed-byte bound and per-line bound precede parsing.
    private static String line(BufferedInputStream in,int[] used)throws IOException{
        ByteArrayOutputStream out=new ByteArrayOutputStream(96);
        int ch;
        while((ch=in.read())!=-1){
            if(++used[0]>EXPANDED||Thread.currentThread().isInterrupted())throw new IOException("Limit");
            if(ch==10)break;
            if(ch==13)continue;
            if(ch<32||ch>126||out.size()>=256)throw new IOException("CSV");
            out.write(ch);
        }
        if(ch==-1&&out.size()==0)return null;
        return new String(out.toByteArray(),StandardCharsets.US_ASCII);
    }
    private static double unit(String s)throws IOException{
        if(!s.matches("(?:0(?:\\.[0-9]{1,12})?|1(?:\\.0{1,12})?)"))throw new IOException("Score");
        double v=Double.parseDouble(s);if(v<0||v>1)throw new IOException("Score");return v;
    }
    private static Scan scan(byte[] bytes,Set<String> ids)throws IOException{
        Scan result=new Scan();int[] used={0};
        try(BufferedInputStream in=new BufferedInputStream(new GZIPInputStream(new ByteArrayInputStream(bytes)),32768)){
            String meta=line(in,used);
            if(meta==null||!meta.startsWith("#model_version:"))throw new IOException("Metadata");
            String[] parts=meta.substring(15).split(",score_date:",-1);
            if(parts.length!=2||!parts[0].matches("[A-Za-z0-9._-]{1,40}"))throw new IOException("Metadata");
            String date=parts[1];if(date.matches(".*[+-][0-9]{4}$"))date=date.substring(0,date.length()-2)+":"+date.substring(date.length()-2);
            try{java.time.OffsetDateTime.parse(date);}catch(Exception e){throw new IOException("Date",e);}
            result.model=parts[0];result.date=date;
            if(!"cve,epss,percentile".equals(line(in,used)))throw new IOException("Header");
            String row;
            while((row=line(in,used))!=null){
                if(++result.count>MAX_ROWS)throw new IOException("Rows");
                String[] columns=row.split(",",-1);
                if(columns.length!=3||!columns[0].matches("CVE-[0-9]{4}-[0-9]{4,19}"))throw new IOException("Row");
                double score=unit(columns[1]),percentile=unit(columns[2]);
                if(ids.contains(columns[0])&&result.scores.put(columns[0],new Score(score,percentile))!=null)throw new IOException("Duplicate CVE");
            }
        }
        if(result.count==0)throw new IOException("Empty");
        return result;
    }
    static Feed parse(byte[] bytes)throws IOException{
        if(bytes.length==0||bytes.length>COMPRESSED)throw new IOException("Size");
        Scan s=scan(bytes,Collections.emptySet());return new Feed(bytes.clone(),s.model,s.date,s.count);
    }
    static Feed query()throws Exception{
        URL url=new URL(SOURCE);
        for(int redirect=0;redirect<=3;redirect++){
            HttpsURLConnection c=(HttpsURLConnection)url.openConnection();
            try{
                c.setInstanceFollowRedirects(false);c.setConnectTimeout(12000);c.setReadTimeout(35000);c.setUseCaches(false);
                c.setRequestProperty("Accept-Encoding","identity");
                int code=c.getResponseCode();
                if(code==301||code==302||code==303||code==307||code==308){
                    String location=c.getHeaderField("Location");if(location==null)throw new IOException("Redirect");
                    URL next=new URL(url,location);
                    if(!"https".equals(next.getProtocol())||!"epss.empiricalsecurity.com".equalsIgnoreCase(next.getHost())||
                        next.getUserInfo()!=null||(next.getPort()!=-1&&next.getPort()!=443)||next.getQuery()!=null||next.getRef()!=null||
                        !next.getPath().matches("/epss_scores-(?:current|[0-9]{4}-[0-9]{2}-[0-9]{2})\\.csv\\.gz"))throw new IOException("Redirect");
                    url=next;continue;
                }
                if(code!=200)throw new IOException("HTTP");
                try(InputStream in=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
                    byte[] buf=new byte[8192];int n;while((n=in.read(buf))!=-1){
                        if(Thread.currentThread().isInterrupted()||out.size()+n>COMPRESSED)throw new IOException("Limit");
                        out.write(buf,0,n);
                    }
                    return parse(out.toByteArray());
                }
            }finally{c.disconnect();}
        }
        throw new IOException("Redirect limit");
    }
}
