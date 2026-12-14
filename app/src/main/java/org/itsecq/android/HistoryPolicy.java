// SPDX-License-Identifier: Apache-2.0
package org.itsecq.android;
import java.nio.charset.StandardCharsets;
import java.time.Instant;

final class HistoryPolicy {
    static final int MAX_BYTES=192*1024, MAX_ROWS=100, MAX_ENTRIES=600;
    static boolean fits(String json){return json.getBytes(StandardCharsets.UTF_8).length<=MAX_BYTES;}
    static boolean advisory(String id){return id.matches("[A-Za-z0-9][A-Za-z0-9._-]{0,119}");}
    static boolean cve(String id){return id.matches("CVE-[0-9]{4}-[0-9]{4,19}");}
    static boolean unit(double n){return Double.isFinite(n)&&n>=0&&n<=1;}
    static boolean state(int n){return n>=0&&n<=3;}
    /** A zero is an observation only when a source returned a result. */
    static String observedCount(int state,int count){return state==1||state==3?Integer.toString(count):"—";}
    /** Failed or unattempted sources cannot carry observed advisory counts. */
    static boolean consistentCount(int state,int count){
        return state(state)&&count>=0&&count<=100&&((state==1||state==3)||count==0);
    }

    static boolean sourceCounts(int declaredOsv,int declaredNvd,int storedOsv,int storedNvd,boolean truncated){
        return storedOsv>=0&&storedNvd>=0&&storedOsv<=declaredOsv&&storedNvd<=declaredNvd
            &&(truncated||(storedOsv==declaredOsv&&storedNvd==declaredNvd));
    }
    static boolean scoreSource(boolean hasKev,boolean hasEpss,int kevState,int epssState){
        return (hasKev||hasEpss)&&(!hasKev||kevState==1)&&(!hasEpss||epssState==1);
    }
    static boolean timestamp(String s){try{Instant.parse(s);return s.length()<=64;}catch(Exception e){return false;}}
    /** Cached feed observations may predate the run, but never postdate its end. */
    static boolean chronological(String start,String finish){
        return timestamp(start)&&timestamp(finish)&&!Instant.parse(finish).isBefore(Instant.parse(start));
    }
    static boolean observationTimestamp(int state,String checked){
        if(!state(state))return false;
        return state==0||state==2?checked.isEmpty():timestamp(checked);
    }
    static boolean observationTime(int state,String checked,String finish){
        if(!state(state)||!timestamp(finish))return false;
        if(state==0||state==2)return checked.isEmpty();
        return timestamp(checked)&&!Instant.parse(checked).isAfter(Instant.parse(finish));
    }

}
