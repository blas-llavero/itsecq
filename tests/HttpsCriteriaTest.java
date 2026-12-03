// SPDX-License-Identifier: Apache-2.0
package org.itsecq.android;

import java.util.*;

public final class HttpsCriteriaTest {
    private static int cases;
    private static void expect(int index,int expected,String... values){
        Map<String,List<String>> h=new HashMap<>();
        if(values.length>0)h.put(HttpsCriteria.HEADERS[index].toLowerCase(Locale.ROOT),Arrays.asList(values));
        int actual=HttpsCriteria.evaluate(index,h);
        if(actual!=expected)throw new AssertionError("case "+cases+" expected "+expected+" got "+actual);
        cases++;
    }
    public static void main(String[] args){
        int m=HttpsCriteria.MATCH,r=HttpsCriteria.REVIEW,u=HttpsCriteria.UNKNOWN;
        expect(0,m,"max-age=31536000; includeSubDomains");
        expect(0,m,"MAX-AGE = 1; preload");
        expect(0,r,"max-age=0");
        expect(0,r);
        expect(0,u,"max-age=1; max-age=2");
        expect(0,u,"max-age=\"123\"");
        expect(0,u,"max-age=-1");
        expect(0,u,"max-age=99999999999999999999");
        expect(0,u,"max-age=1","max-age=2");
        expect(0,u,"max-age=1; unsupported");
        expect(1,m,"nosniff");
        expect(1,m," NOSNIFF ");
        expect(1,r,"sniff");
        expect(1,r);
        expect(1,u,"nosniff, nosniff");
        expect(1,u,"nosniff","nosniff");
        expect(2,m,"DENY");
        expect(2,m,"sameorigin");
        expect(2,r,"ALLOW-FROM https://example.invalid");
        expect(2,r);
        expect(2,u,"DENY, SAMEORIGIN");
        Map<String,List<String>> h=new HashMap<>();
        h.put("Strict-Transport-Security",Collections.singletonList("max-age=1"));
        h.put("strict-transport-security",Collections.singletonList("max-age=2"));
        if(HttpsCriteria.evaluate(0,h)!=u)throw new AssertionError("duplicate keys");
        cases++;
        h.clear();h.put("X-Content-Type-Options",Collections.singletonList("nosniff"));
        for(int code:new int[]{301,401,404,500,-1}){
            HttpsCriteria result=new HttpsCriteria("example.invalid","2026-01-01T00:00:00Z",code,h);
            for(int state:result.outcomes)if(state!=u)throw new AssertionError("non-2xx");
            cases++;
        }
        HttpsCriteria result=new HttpsCriteria("example.invalid","2026-01-01T00:00:00Z",200,h);
        if(result.outcomes[0]!=r||result.outcomes[1]!=m||result.outcomes[2]!=r)throw new AssertionError("2xx");
        cases++;
        System.out.println("HTTPS criteria: "+cases+" cases passed");
    }
}
