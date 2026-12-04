// SPDX-License-Identifier: Apache-2.0
package org.itsecq.android;
import java.io.*;
import java.util.*;
import java.util.zip.GZIPOutputStream;
import java.nio.charset.StandardCharsets;
public final class EpssFeedTest {
    static byte[] gzip(String s)throws IOException{
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        try(GZIPOutputStream g=new GZIPOutputStream(out)){g.write(s.getBytes(StandardCharsets.US_ASCII));}
        return out.toByteArray();
    }
    static void check(boolean b){if(!b)throw new AssertionError();}
    static final String HEAD="#model_version:v2026.06.15,score_date:2026-12-04T12:00:00Z\ncve,epss,percentile\n";
    static void bad(String s)throws Exception{try{EpssFeed.parse(gzip(s));throw new AssertionError("accepted bad feed");}catch(IOException expected){}}
    public static void main(String[] args)throws Exception{
        EpssFeed.Feed f=EpssFeed.parse(gzip(HEAD+"CVE-2026-1234,0.25000,0.99000\nCVE-2026-9999,0,1\n"));
        check(f.count==2&&f.model.equals("v2026.06.15"));
        Map<String,EpssFeed.Score> scores=f.lookup(new HashSet<>(Arrays.asList("CVE-2026-1234","CVE-2026-9999","CVE-2026-5555")));
        check(scores.size()==2&&scores.get("CVE-2026-1234").probability==0.25&&scores.get("CVE-2026-9999").probability==0);
        bad(HEAD+"CVE-2026-1234,1.1,0.5\n");
        bad(HEAD+"invalid,0.5,0.5\n");
        bad(HEAD+"CVE-2026-1234,NaN,0.5\n");
        bad(HEAD);
        bad("cve,epss,percentile\nCVE-2026-1234,0.5,0.5\n");
        EpssFeed.Feed dup=EpssFeed.parse(gzip(HEAD+"CVE-2026-1234,0.5,0.5\nCVE-2026-1234,0.6,0.6\n"));
        try{dup.lookup(Collections.singleton("CVE-2026-1234"));throw new AssertionError("duplicate match");}catch(IOException expected){}
        byte[] truncated=gzip(HEAD+"CVE-2026-1234,0.5,0.5\n");
        try{EpssFeed.parse(Arrays.copyOf(truncated,truncated.length-5));throw new AssertionError("truncation");}catch(IOException expected){}
        System.out.println("EPSS parser tests passed");
    }
}
