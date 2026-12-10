// SPDX-License-Identifier: Apache-2.0
package org.itsecq.android;
import java.util.*;

/** Compare observed source records, not confirmed vulnerabilities or physical assets. */
final class AdvisoryDelta {
    enum Status { NEW, PERSISTENT, ABSENT, UNCERTAIN_BEFORE, UNCERTAIN_AFTER }
    static final class Group {
        final String asset, name, product, version, source, coordinate;
        final boolean complete;
        final Map<String,String> advisories;
        Group(String asset,String name,String product,String version,String source,String coordinate,boolean complete,Map<String,String> advisories){
            this.asset=asset;this.name=name;this.product=product;this.version=version;this.source=source;this.coordinate=coordinate;this.complete=complete;
            this.advisories=Collections.unmodifiableMap(new TreeMap<>(advisories));
        }
        String key(){return asset+"|"+source;}
        boolean comparable(Group other){return other!=null&&key().equals(other.key())&&product.equals(other.product)&&!coordinate.isEmpty()&&coordinate.equals(other.coordinate);}
    }
    static final class Change {
        final Status status;final Group before,after;final String id;
        Change(Status status,Group before,Group after,String id){this.status=status;this.before=before;this.after=after;this.id=id;}
    }
    static String nvdIdentity(String cpe,String version){
        String[] parts=cpe.split(":",-1);
        if(parts.length!=13||!"cpe".equals(parts[0])||!"2.3".equals(parts[1])||!version.equals(parts[5])||version.isEmpty())return "";
        parts[5]="";return String.join(":",parts);
    }
    private static Map<String,Group> index(List<Group> rows){
        if(rows.size()>200)throw new IllegalArgumentException("Limit");
        Map<String,Group> out=new TreeMap<>();
        for(Group g:rows)if(out.put(g.key(),g)!=null)throw new IllegalArgumentException("Duplicate group");
        return out;
    }
    static List<Change> compare(List<Group> previous,List<Group> current){
        Map<String,Group> old=index(previous),now=index(current);
        Set<String> keys=new TreeSet<>(old.keySet());keys.addAll(now.keySet());
        List<Change> out=new ArrayList<>();
        for(String key:keys){
            Group a=old.get(key),b=now.get(key);
            boolean compatible=a!=null&&a.comparable(b);
            if(a!=null)for(String id:a.advisories.keySet()){
                if(compatible&&b.advisories.containsKey(id))out.add(new Change(Status.PERSISTENT,a,b,id));
                else out.add(new Change(compatible&&a.complete&&b.complete?Status.ABSENT:Status.UNCERTAIN_BEFORE,a,b,id));
            }
            if(b!=null)for(String id:b.advisories.keySet()){
                if(compatible&&a.advisories.containsKey(id))continue;
                out.add(new Change(compatible&&a.complete&&b.complete?Status.NEW:Status.UNCERTAIN_AFTER,a,b,id));
            }
        }
        return out;
    }
}
