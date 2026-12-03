// SPDX-License-Identifier: Apache-2.0
package org.itsecq.android;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;

/** Transparent review queue, not a risk score or a mandatory SLA. */
final class RemediationPriority {
    static final int NO_DATE=3, INVALID_DATE=4, OVERDUE=0, TODAY=1, UPCOMING=2;
    static final class Rank implements Comparable<Rank>{
        final int severity,criticality,deadline,stage;
        final LocalDate date;
        Rank(int severity,int criticality,String due,int stage,LocalDate today){
            if(severity<0||severity>5||criticality<0||criticality>4||stage<0||stage>2)throw new IllegalArgumentException("Invalid rank");
            this.severity=severity;this.criticality=criticality;this.stage=stage;
            LocalDate parsed=null;int state=NO_DATE;
            if(due!=null&&!due.isEmpty()){
                try{
                    if(!due.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}"))throw new DateTimeParseException("Date",due,0);
                    parsed=LocalDate.parse(due);state=parsed.isBefore(today)?OVERDUE:parsed.equals(today)?TODAY:UPCOMING;
                }catch(DateTimeParseException e){state=INVALID_DATE;}
            }
            date=parsed;deadline=state;
        }
        // Unknown severity gets its own review group, ahead of ranked known severity.
        // Unknown criticality does not become low; review it before known criticalities.
        private int severityOrder(){return severity==0?0:severity;}
        private int criticalityOrder(){return criticality==0?0:5-criticality;}
        @Override public int compareTo(Rank other){
            int c=Integer.compare(severityOrder(),other.severityOrder());
            if(c==0)c=Integer.compare(criticalityOrder(),other.criticalityOrder());
            if(c==0)c=Integer.compare(deadline,other.deadline);
            if(c==0&&date!=null&&other.date!=null)c=date.compareTo(other.date);
            if(c==0)c=Integer.compare(stage,other.stage);
            return c;
        }
    }
    static boolean eligible(int review,int remediation){return review==2&&remediation>=0&&remediation<3;}
}
