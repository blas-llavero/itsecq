// SPDX-License-Identifier: Apache-2.0
package org.itsecq.android;

import java.io.*;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;

/** Exercises production query/parsing code with a fake transport; never opens a socket. */
public class SourceParserTest {
    private static final String CPE="cpe:2.3:a:fixture:fixture:1:*:*:*:*:*:*:*";
    private static JSONObject json(String text)throws Exception{
        return SourcePayload.readObject(new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8)),2*1024*1024);
    }
    private static JSONObject osv(String... ids)throws Exception{
        JSONArray rows=new JSONArray();
        for(String id:ids)rows.put(new JSONObject().put("id",id));
        return new JSONObject().put("vulns",rows);
    }
    private static JSONObject cve(String id,String status)throws Exception{
        return new JSONObject().put("cve",new JSONObject().put("id",id).put("vulnStatus",status));
    }
    private static JSONObject nvd(int total,JSONObject... rows)throws Exception{
        JSONArray list=new JSONArray();for(JSONObject row:rows)list.put(row);
        return new JSONObject().put("totalResults",total).put("startIndex",0).put("resultsPerPage",rows.length).put("vulnerabilities",list);
    }
    interface Checked {void run()throws Exception;}
    private static void rejects(Checked task)throws Exception{
        try{task.run();fail("Invalid input accepted");}catch(IOException|JSONException expected){}
    }
    @Test public void boundedWire()throws Exception{
        assertEquals(0,json("{}").length());
        assertEquals("Català 中文",json("{\"text\":\"Català 中文\"}").getString("text"));
        for(String invalid:new String[]{"","[]","{} {}","{\"a\":","{\"x\":\"bad\ntext\"}","{/* comment */\"a\":1}","{'a':1}","{\"a\":1}\u0000"})
            rejects(()->json(invalid));
        rejects(()->json("{\"a\":"+"[".repeat(49)+"0"+"]".repeat(49)+"}"));
        rejects(()->SourcePayload.readObject(new ByteArrayInputStream(new byte[]{(byte)0xc3,0x28}),100));
        rejects(()->SourcePayload.readObject(new ByteArrayInputStream("{}".getBytes(StandardCharsets.UTF_8)),1));
    }
    @Test public void boundedNumericTokens()throws Exception{
        rejects(()->SourcePayload.parseObject("{\"x\":"+"9".repeat(1001)+"}",4096));
        assertEquals(2,SourcePayload.parseObject("{\"x\":2}",100).getInt("x"));
        assertEquals(1200,SourcePayload.parseObject("{\"x\":\""+"9".repeat(1200)+"\"}",4096).getString("x").length());
    }
    @Test public void boundedLocalJson()throws Exception{
        assertEquals("Català",SourcePayload.parseObject("{\"x\":\"Català\"}",100).getString("x"));
        rejects(()->SourcePayload.parseObject("{\"x\":\"中文\"}",12));
        rejects(()->SourcePayload.parseObject("{} {}",100));
        rejects(()->SourcePayload.parseObject("{\"x\":"+"[".repeat(49)+"0"+"]".repeat(49)+"}",1000));
        rejects(()->SourcePayload.parseObject(null,100));
    }
    @Test public void osvEmptyAndValidation()throws Exception{
        OsvClient.Result empty=OsvClient.query("PyPI","fixture","1",p->json("{}"));
        assertTrue(empty.entries.isEmpty());assertFalse(empty.partial);
        for(String invalid:new String[]{"{\"unexpected\":true}","{\"vulns\":{}}","{\"next_page_token\":12}","{\"code\":429}","{\"vulns\":[{\"id\":12}]}","{\"vulns\":[{\"id\":\"A\",\"withdrawn\":true}]}"})
            rejects(()->OsvClient.query("PyPI","fixture","1",p->json(invalid)));
        rejects(()->OsvClient.query("PyPI","bad package","1",p->{fail("Invalid coordinates sent");return json("{}");}));
    }
    @Test public void osvPaginationAndWithdrawal()throws Exception{
        JSONObject first=osv("OSV-A","OSV-B").put("next_page_token","page2");
        JSONObject second=osv("OSV-B","OSV-C");
        second.getJSONArray("vulns").put(new JSONObject().put("id","OSV-W").put("withdrawn","2025-01-01T00:00:00Z"));
        int[] calls={0};
        OsvClient.Result result=OsvClient.query("PyPI","fixture","1",p->{
            assertEquals("fixture",p.getJSONObject("package").getString("name"));
            assertEquals("1",p.getString("version"));
            if(calls[0]++==0){assertFalse(p.has("page_token"));return first;}
            assertEquals("page2",p.getString("page_token"));return second;
        });
        assertEquals(2,calls[0]);assertEquals(3,result.entries.size());assertTrue(result.partial);
        rejects(()->OsvClient.query("PyPI","fixture","1",p->osv("OSV-A").put("next_page_token","repeat")));
        int[] pages={0};
        result=OsvClient.query("PyPI","fixture","1",p->osv("OSV-"+pages[0]).put("next_page_token","p"+(++pages[0])));
        assertEquals(3,pages[0]);assertTrue(result.partial);
        String[] ids=new String[101];for(int i=0;i<ids.length;i++)ids[i]="OSV-"+i;
        result=OsvClient.query("PyPI","fixture","1",p->osv(ids));
        assertEquals(100,result.entries.size());assertTrue(result.partial);
    }
    @Test public void osvAliasAndFixedHint()throws Exception{
        JSONObject response=json("{\"vulns\":[{\"id\":\"OSV-A\",\"aliases\":[\"CVE-2025-1234\",\"not-a-cve\"],\"affected\":[{\"package\":{\"ecosystem\":\"PyPI\",\"name\":\"fixture\"},\"ranges\":[{\"type\":\"ECOSYSTEM\",\"events\":[{\"fixed\":\"2.0\"}]}]},{\"package\":{\"ecosystem\":\"PyPI\",\"name\":\"other\"},\"ranges\":[{\"type\":\"ECOSYSTEM\",\"events\":[{\"fixed\":\"99.0\"}]}]}]}]}");
        OsvClient.Advisory entry=OsvClient.query("PyPI","fixture","1",p->response).entries.get(0);
        assertEquals("CVE-2025-1234",entry.aliases);assertEquals("2.0",entry.fixed);
    }
    @Test public void nvdCountsAndStatuses()throws Exception{
        NvdClient.Result empty=NvdClient.query(CPE,"1",c->nvd(0));
        assertTrue(empty.entries.isEmpty());assertFalse(empty.partial);
        JSONObject a=cve("CVE-2025-1234","Analyzed"),b=cve("CVE-2025-1235","Rejected");
        NvdClient.Result result=NvdClient.query(CPE,"1",c->nvd(2,a,b));
        assertEquals(1,result.entries.size());assertFalse(result.partial);
        assertTrue(NvdClient.query(CPE,"1",c->nvd(2,a,a)).partial);
        assertTrue(NvdClient.query(CPE,"1",c->nvd(3,a)).partial);
        assertTrue(NvdClient.query(CPE,"1",c->nvd(1,cve("CVE-2025-1236",""))).partial);
        rejects(()->NvdClient.query(CPE,"1",c->nvd(1)));
        rejects(()->NvdClient.query(CPE,"1",c->nvd(1,a).put("totalResults","1")));
        rejects(()->NvdClient.query(CPE,"1",c->nvd(1,a).put("startIndex",1)));
        rejects(()->NvdClient.query(CPE,"2",c->{fail("Mismatched version sent");return nvd(0);}));
    }
    @Test public void nvdScoreAndReferences()throws Exception{
        JSONObject row=json("{\"cve\":{\"id\":\"CVE-2025-1234\",\"vulnStatus\":\"Analyzed\",\"metrics\":{\"cvssMetricV31\":[{\"source\":\"vendor\",\"type\":\"Secondary\",\"cvssData\":{\"version\":\"3.1\",\"baseScore\":5.0}},{\"source\":\"nvd@nist.gov\",\"type\":\"Primary\",\"cvssData\":{\"version\":\"3.1\",\"baseScore\":8.2}}]},\"references\":[{\"url\":\"https://example.invalid/advisory\",\"tags\":[\"Vendor Advisory\"]},{\"url\":\"http://example.invalid/unsafe\",\"tags\":[\"Vendor Advisory\"]}]}}");
        NvdClient.Advisory found=NvdClient.query(CPE,"1",c->nvd(1,row)).entries.get(0);
        assertTrue(found.score.contains("8.2"));assertTrue(found.score.contains("nvd@nist.gov"));
        assertEquals(Collections.singletonList("https://example.invalid/advisory"),found.vendorReferences);
    }
    @Test public void simulatedFailuresAndCancellation()throws Exception{
        for(int status:new int[]{301,403,429,500,503}){
            rejects(()->OsvClient.query("PyPI","fixture","1",p->{SourceQuality.requireSuccess(status);return json("{}");}));
            rejects(()->NvdClient.query(CPE,"1",c->{SourceQuality.requireSuccess(status);return nvd(0);}));
        }
        rejects(()->OsvClient.query("PyPI","fixture","1",p->{throw new SocketTimeoutException();}));
        rejects(()->NvdClient.query(CPE,"1",c->{throw new IOException("offline");}));
        int[] requests={0};
        rejects(()->OsvClient.query("PyPI","fixture","1",p->{if(requests[0]++==0)return osv("OSV-A").put("next_page_token","next");throw new IOException("offline");}));
        assertEquals(2,requests[0]);
        try{
            Thread.currentThread().interrupt();
            rejects(()->OsvClient.query("PyPI","fixture","1",p->{fail("Interrupted request sent");return json("{}");}));
            rejects(()->NvdClient.query(CPE,"1",c->{fail("Interrupted request sent");return nvd(0);}));
        }finally{Thread.interrupted();}
    }
}
