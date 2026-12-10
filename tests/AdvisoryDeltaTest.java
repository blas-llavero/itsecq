// SPDX-License-Identifier: Apache-2.0
package org.itsecq.android;
import java.util.*;
public final class AdvisoryDeltaTest {
    static AdvisoryDelta.Group row(String id,String version,String coordinate,boolean full,String... ids){
        Map<String,String> map=new TreeMap<>();for(String x:ids)map.put(x,"");
        return new AdvisoryDelta.Group(id,"test","product",version,"OSV",coordinate,full,map);
    }
    static void check(boolean b){if(!b)throw new AssertionError();}
    static long count(List<AdvisoryDelta.Change> changes,AdvisoryDelta.Status s){return changes.stream().filter(x->x.status==s).count();}
    public static void main(String[] args){
        AdvisoryDelta.Group a=row("a","1","pkg",true,"A","B"),b=row("a","2","pkg",true,"B","C");
        List<AdvisoryDelta.Change> c=AdvisoryDelta.compare(Arrays.asList(a),Arrays.asList(b));
        check(count(c,AdvisoryDelta.Status.NEW)==1&&count(c,AdvisoryDelta.Status.PERSISTENT)==1&&count(c,AdvisoryDelta.Status.ABSENT)==1);
        c=AdvisoryDelta.compare(Arrays.asList(a),Arrays.asList(row("a","2","pkg",false,"B","C")));
        check(count(c,AdvisoryDelta.Status.PERSISTENT)==1&&count(c,AdvisoryDelta.Status.UNCERTAIN_BEFORE)==1&&count(c,AdvisoryDelta.Status.UNCERTAIN_AFTER)==1);
        c=AdvisoryDelta.compare(Arrays.asList(a),Arrays.asList(row("a","2","other",true,"A")));
        check(count(c,AdvisoryDelta.Status.PERSISTENT)==0&&count(c,AdvisoryDelta.Status.UNCERTAIN_BEFORE)==2&&count(c,AdvisoryDelta.Status.UNCERTAIN_AFTER)==1);
        c=AdvisoryDelta.compare(Arrays.asList(a),Collections.emptyList());check(count(c,AdvisoryDelta.Status.UNCERTAIN_BEFORE)==2);
        c=AdvisoryDelta.compare(Arrays.asList(row("a","1","pkg",true)),Arrays.asList(b));check(count(c,AdvisoryDelta.Status.NEW)==2);
        c=AdvisoryDelta.compare(Arrays.asList(a),Arrays.asList(row("b","1","pkg",true,"A")));check(count(c,AdvisoryDelta.Status.NEW)==0);
        check(AdvisoryDelta.nvdIdentity("cpe:2.3:a:vendor:product:1:*:*:*:*:*:*:*","1").equals(AdvisoryDelta.nvdIdentity("cpe:2.3:a:vendor:product:2:*:*:*:*:*:*:*","2")));
        check(AdvisoryDelta.nvdIdentity("invalid","1").isEmpty());
        try{AdvisoryDelta.compare(Arrays.asList(a,a),Collections.emptyList());throw new AssertionError();}catch(IllegalArgumentException expected){}
    }
}
