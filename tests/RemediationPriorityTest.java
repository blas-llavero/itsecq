// SPDX-License-Identifier: Apache-2.0
package org.itsecq.android;
import java.time.LocalDate;
public final class RemediationPriorityTest{
    static final LocalDate TODAY=LocalDate.of(2026,1,15);
    static int cases;
    static RemediationPriority.Rank rank(int s,int c,String d,int stage){return new RemediationPriority.Rank(s,c,d,stage,TODAY);}
    static void before(RemediationPriority.Rank a,RemediationPriority.Rank b){if(a.compareTo(b)>=0||b.compareTo(a)<=0)throw new AssertionError("Order");cases++;}
    static void check(boolean b){if(!b)throw new AssertionError("Case "+cases);cases++;}
    public static void main(String[] args){
        before(rank(0,1,"",0),rank(1,4,"",0));
        before(rank(1,1,"",0),rank(2,4,"2026-01-01",0));
        before(rank(2,0,"",0),rank(2,4,"",0));
        before(rank(2,4,"",0),rank(2,3,"",0));
        before(rank(2,3,"2026-01-01",2),rank(2,3,"2026-01-15",0));
        before(rank(2,3,"2026-01-15",2),rank(2,3,"2026-01-16",0));
        before(rank(2,3,"2026-01-16",0),rank(2,3,"2026-02-01",0));
        before(rank(2,3,"2026-02-01",0),rank(2,3,"",0));
        before(rank(2,3,"",0),rank(2,3,"bad",0));
        before(rank(2,3,"",0),rank(2,3,"",1));
        before(rank(2,3,"",1),rank(2,3,"",2));
        check(rank(2,3,"2026-02-30",0).deadline==RemediationPriority.INVALID_DATE);
        check(rank(2,3,"2026-01-15",0).deadline==RemediationPriority.TODAY);
        check(rank(2,3,"",0).compareTo(rank(2,3,"",0))==0);
        for(int review=0;review<4;review++)for(int stage=0;stage<4;stage++)check(RemediationPriority.eligible(review,stage)==(review==2&&stage<3));
        System.out.println("Remediation priority: "+cases+" cases passed");
    }
}
