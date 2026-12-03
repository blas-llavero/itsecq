// SPDX-License-Identifier: Apache-2.0
package org.itsecq.android;

import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Narrow, deterministic checks of one authorized HTTPS HEAD response. */
final class HttpsCriteria {
    static final int MATCH=0, REVIEW=1, UNKNOWN=2;
    static final String[] HEADERS={"Strict-Transport-Security","X-Content-Type-Options","X-Frame-Options"};
    final String host,utc;
    final int status;
    final int[] outcomes;
    HttpsCriteria(String host,String utc,int status,Map<String,List<String>> fields){
        this.host=host;this.utc=utc;this.status=status;outcomes=new int[HEADERS.length];
        for(int i=0;i<HEADERS.length;i++)outcomes[i]=status>=200&&status<300?evaluate(i,fields):UNKNOWN;
    }
    static int evaluate(int index,Map<String,List<String>> fields){
        String value=null;int count=0;
        for(Map.Entry<String,List<String>> entry:fields.entrySet()){
            if(entry.getKey()==null||!HEADERS[index].equalsIgnoreCase(entry.getKey()))continue;
            if(entry.getValue()==null)return UNKNOWN;
            for(String v:entry.getValue()){if(++count>1)return UNKNOWN;value=v;}
        }
        if(count==0)return REVIEW;
        if(value==null||value.length()>4096)return UNKNOWN;
        value=value.trim();
        if(index==0){
            // Deliberately narrow subset: one unquoted numeric max-age and optional
            // includeSubDomains/preload flags. Other syntax is not evaluated.
            String[] parts=value.split(";",-1);String age=null;boolean sub=false,preload=false;
            for(String part:parts){
                part=part.trim();String lower=part.toLowerCase(Locale.ROOT);
                if(lower.matches("max-age[ \t]*=[ \t]*[0-9]{1,18}")){
                    if(age!=null)return UNKNOWN;
                    age=part.substring(part.indexOf('=')+1).trim();
                }else if(lower.equals("includesubdomains")&&!sub)sub=true;
                else if(lower.equals("preload")&&!preload)preload=true;
                else return UNKNOWN;
            }
            if(age==null)return UNKNOWN;
            return Long.parseLong(age)>0?MATCH:REVIEW;
        }
        if(value.indexOf(',')>=0||value.indexOf(';')>=0)return UNKNOWN;
        if(index==1)return value.equalsIgnoreCase("nosniff")?MATCH:REVIEW;
        if(index==2)return value.equalsIgnoreCase("DENY")||value.equalsIgnoreCase("SAMEORIGIN")?MATCH:REVIEW;
        return UNKNOWN;
    }
}
