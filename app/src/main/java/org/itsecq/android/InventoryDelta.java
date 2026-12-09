// SPDX-License-Identifier: Apache-2.0
package org.itsecq.android;

import java.util.*;

/** Compare worksheet records by stable local UUID only; never infer physical identity. */
final class InventoryDelta {
    static final class Row {
        final String id;
        final List<String> fields;
        Row(String id,String... fields){
            if(!UUID.fromString(id).toString().equals(id)||fields.length!=6)throw new IllegalArgumentException("Invalid row");
            this.id=id;this.fields=Collections.unmodifiableList(new ArrayList<>(Arrays.asList(fields)));
            if(this.fields.contains(null))throw new IllegalArgumentException("Null field");
        }
    }
    static final class Change {
        final Row before,after;
        final List<Integer> fields;
        Change(Row before,Row after,List<Integer> fields){
            this.before=before;this.after=after;this.fields=Collections.unmodifiableList(new ArrayList<>(fields));
        }
    }
    static final class Result {
        final List<Row> added,missing;
        final List<Change> changed;
        final int unchanged;
        Result(List<Row> added,List<Row> missing,List<Change> changed,int unchanged){
            this.added=Collections.unmodifiableList(new ArrayList<>(added));
            this.missing=Collections.unmodifiableList(new ArrayList<>(missing));
            this.changed=Collections.unmodifiableList(new ArrayList<>(changed));this.unchanged=unchanged;
        }
    }
    private static Map<String,Row> index(List<Row> rows){
        if(rows.size()>100)throw new IllegalArgumentException("Limit");
        Map<String,Row> indexed=new LinkedHashMap<>();
        for(Row row:rows)if(indexed.put(row.id,row)!=null)throw new IllegalArgumentException("Duplicate ID");
        return indexed;
    }
    static Result compare(List<Row> previous,List<Row> current){
        Map<String,Row> old=index(previous),now=index(current);
        List<Row> added=new ArrayList<>(),missing=new ArrayList<>();
        List<Change> changed=new ArrayList<>();int unchanged=0;
        for(Row row:now.values()){
            Row prior=old.get(row.id);
            if(prior==null){added.add(row);continue;}
            List<Integer> fields=new ArrayList<>();
            for(int i=0;i<row.fields.size();i++)if(!prior.fields.get(i).equals(row.fields.get(i)))fields.add(i);
            if(fields.isEmpty())unchanged++;else changed.add(new Change(prior,row,fields));
        }
        for(Row row:old.values())if(!now.containsKey(row.id))missing.add(row);
        return new Result(added,missing,changed,unchanged);
    }
}
