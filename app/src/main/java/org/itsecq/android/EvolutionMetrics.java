// SPDX-License-Identifier: Apache-2.0
package org.itsecq.android;

import java.util.List;

/** Counts observations and auditor-declared retests, never computes a risk/compliance score. */
final class EvolutionMetrics {
    static int[] observations(List<AdvisoryDelta.Change> changes){
        int[] counts=new int[AdvisoryDelta.Status.values().length];
        for(AdvisoryDelta.Change c:changes)counts[c.status.ordinal()]++;
        return counts;
    }
    static final class Remediation {
        int confirmed,open,closedWithRetest,closedWithoutRetest;
        void add(int review,int remediation,String retest){
            if(review!=2)return;
            confirmed++;
            if(remediation!=3)open++;
            else if(retest!=null&&!retest.trim().isEmpty())closedWithRetest++;
            else closedWithoutRetest++;
        }
    }
}
