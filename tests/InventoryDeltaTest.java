// SPDX-License-Identifier: Apache-2.0
package org.itsecq.android;
import java.util.*;
public final class InventoryDeltaTest {
    static InventoryDelta.Row row(int id,String name,String version){
        return new InventoryDelta.Row(String.format(Locale.ROOT,"00000000-0000-0000-0000-%012d",id),name,"package",version,"owner","software","unknown");
    }
    static void check(boolean value){if(!value)throw new AssertionError();}
    public static void main(String[] args){
        InventoryDelta.Row a=row(1,"a","1"),b=row(2,"b","1"),c=row(3,"c","1");
        InventoryDelta.Result r=InventoryDelta.compare(Arrays.asList(a,b,c),Arrays.asList(row(1,"a","2"),row(4,"b","1"),c));
        check(r.added.size()==1&&r.added.get(0).id.equals(row(4,"b","1").id));
        check(r.missing.size()==1&&r.missing.get(0).id.equals(b.id));
        check(r.changed.size()==1&&r.changed.get(0).fields.equals(Collections.singletonList(2)));
        check(r.unchanged==1);
        check(InventoryDelta.compare(Arrays.asList(a,b),Arrays.asList(b,a)).unchanged==2);
        check(InventoryDelta.compare(Collections.emptyList(),Collections.emptyList()).unchanged==0);
        check(InventoryDelta.compare(Collections.singletonList(a),Collections.singletonList(row(1,"renamed","3"))).changed.get(0).fields.equals(Arrays.asList(0,2)));
        try{InventoryDelta.compare(Arrays.asList(a,a),Collections.emptyList());throw new AssertionError("duplicate accepted");}catch(IllegalArgumentException expected){}
        try{InventoryDelta.compare(Collections.emptyList(),Collections.nCopies(101,a));throw new AssertionError("limit accepted");}catch(IllegalArgumentException expected){}
    }
}
