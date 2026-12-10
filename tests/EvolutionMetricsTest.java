// SPDX-License-Identifier: Apache-2.0
package org.itsecq.android;
import java.util.*;
public final class EvolutionMetricsTest {
    static void check(boolean value){if(!value)throw new AssertionError();}
    public static void main(String[] args){
        List<AdvisoryDelta.Change> changes=new ArrayList<>();
        for(AdvisoryDelta.Status status:AdvisoryDelta.Status.values())changes.add(new AdvisoryDelta.Change(status,null,null,"fixture"));
        changes.add(new AdvisoryDelta.Change(AdvisoryDelta.Status.NEW,null,null,"second"));
        int[] counts=EvolutionMetrics.observations(changes);
        check(counts[AdvisoryDelta.Status.NEW.ordinal()]==2);
        check(Arrays.stream(counts).sum()==6);
        check(Arrays.stream(EvolutionMetrics.observations(Collections.emptyList())).sum()==0);
        EvolutionMetrics.Remediation r=new EvolutionMetrics.Remediation();
        r.add(0,3,"note");r.add(2,0,"");r.add(2,2,"note");r.add(2,3,"auditor retest");r.add(2,3,"  ");r.add(2,3,null);
        check(r.confirmed==5&&r.open==2&&r.closedWithRetest==1&&r.closedWithoutRetest==2);
    }
}
