// SPDX-License-Identifier: Apache-2.0
package org.itsecq.android;

import org.junit.Test;
import static org.junit.Assert.*;

public class ReviewIndexTest {
    @Test public void mixedMarkChanges(){
        ReviewIndex.MarkHistory h=new ReviewIndex.MarkHistory();
        boolean[] marks={true,false,true,false};
        java.util.BitSet rows=new java.util.BitSet();
        rows.set(0,2);h.remove(rows,marks);
        assertTrue(h.undoRemoval());
        assertEquals("1",h.undoNumbers());
        assertTrue(!marks[0]&&!marks[1]&&marks[2]);
        h.apply(rows,marks);h.undo(marks);h.undo(marks);
        assertTrue(marks[0]&&!marks[1]&&marks[2]&&h.redoRemoval());
        rows.clear();h.remove(rows,marks);
        h.redo(marks);
        assertTrue(!marks[0]&&!marks[1]&&marks[2]&&!h.redoRemoval());
        h.redo(marks);
        assertTrue(marks[0]&&marks[1]&&marks[2]);
        h.undo(marks);rows.set(2);h.remove(rows,marks);
        assertEquals(0,h.redoSize());
    }
    @Test public void redoAndBranch(){
        ReviewIndex.MarkHistory h=new ReviewIndex.MarkHistory();
        boolean[] marks={false,false,true,false,false};
        java.util.BitSet rows=new java.util.BitSet();
        rows.set(0,4);
        h.apply(rows,marks);
        assertEquals("1–2, 4",h.undoNumbers());
        rows.set(4);h.apply(rows,marks);
        h.undo(marks);h.undo(marks);
        assertEquals("1–2, 4",h.redoNumbers());
        assertEquals(3,h.redoSize());
        rows.clear();h.apply(rows,marks);
        h.redo(marks);
        assertTrue(marks[0]&&marks[1]&&marks[2]&&marks[3]&&!marks[4]);
        assertEquals("5",h.redoNumbers());
        h.undo(marks);
        rows.set(1);h.apply(rows,marks);
        h.redo(marks);
        assertEquals(0,h.redoSize());
        assertTrue(!marks[0]&&marks[1]&&marks[2]&&!marks[3]&&!marks[4]);
    }
    @Test public void undoOnlyBatchAdditions(){
        ReviewIndex.MarkHistory history=new ReviewIndex.MarkHistory();
        boolean[] marks={false,true,false,false};
        java.util.BitSet rows=new java.util.BitSet();
        rows.set(0,3);
        history.apply(rows,marks);
        history.apply(rows,marks);
        assertEquals(2,history.lastSize());
        assertTrue(marks[0]&&marks[1]&&marks[2]&&!marks[3]);
        rows.clear();rows.set(2,4);
        history.apply(rows,marks);
        assertEquals(1,history.lastSize());
        history.undo(marks);
        assertTrue(marks[0]&&marks[1]&&marks[2]&&!marks[3]);
        history.undo(marks);
        history.undo(marks);
        assertTrue(!marks[0]&&marks[1]&&!marks[2]&&!marks[3]);
        assertEquals(0,history.lastSize());
    }
    @Test public void filteredCounts(){
        ReviewIndex.Counts counts=new ReviewIndex.Counts();
        counts.add(0,true,false);
        counts.add(3,false,true);
        counts.add(4,false,true);
        counts.add(1,true,false);
        assertArrayEquals(new int[]{4,1,1,1,1,1,3,3,2},counts.all);
        assertArrayEquals(new int[]{2,0,1,1,1,0,2,2,2},counts.marked);
        assertEquals(1,counts.count(ReviewIndex.PENDING,false));
        assertEquals(0,counts.count(ReviewIndex.PENDING,true));
    }
    @Test public void stableIssueOrder(){
        int[] states={0,2,4,3,1,3,2};
        ReviewIndex.Order sorted=new ReviewIndex.Order(states,true);
        assertArrayEquals(new int[]{3,5,1,6,0,2,4},sorted.rows);
        for(int i=0;i<states.length;i++)assertEquals(i,sorted.rows[sorted.position(i)]);
        states[3]=1;
        assertEquals(3,sorted.rows[0]);
        assertArrayEquals(new int[]{5,1,6,0,2,3,4},new ReviewIndex.Order(states,true).rows);
        assertArrayEquals(new int[]{0,1,2,3,4,5,6},new ReviewIndex.Order(states,false).rows);
    }
    @Test public void resumeInFilteredOrder(){
        ReviewIndex.Order order=new ReviewIndex.Order(new int[]{2,0,3,1},true);
        ReviewIndex.Cursor live=new ReviewIndex.Cursor(order,0,i->i!=1);
        assertEquals(2,live.position);assertEquals(3,live.total);assertEquals(0,live.resume);
        assertEquals(2,live.previous);assertEquals(3,live.next);
        ReviewIndex.Cursor removed=new ReviewIndex.Cursor(order,0,i->i==2||i==3);
        assertEquals(0,removed.position);assertEquals(2,removed.total);assertEquals(3,removed.resume);
        assertEquals(2,new ReviewIndex.Cursor(order,0,i->i==2).resume);
        assertEquals(-1,new ReviewIndex.Cursor(order,0,i->false).resume);
    }
    @Test public void notePresence(){
        assertFalse(ReviewIndex.hasNote(""));
        assertFalse(ReviewIndex.hasNote(" \t\n\u00a0\u200b\u200f\u3000\ufeff"));
        assertTrue(ReviewIndex.hasNote("\u200fدليل"));
        assertTrue(ReviewIndex.hasNote("證據"));
        assertTrue(ReviewIndex.hasNote(" 0 "));
    }
    @Test public void followUpGroups(){
        String[] labels={"Pending","Pass","Partial","Fail","NA"};
        String[] filters={"","","Missing","","Reason","Draft"};
        assertEquals("Fail · 2, 7\nPartial · 3\nMissing · 2, 6\nReason · 4\nDraft · 5\nPending · 1, 5\n",
            ReviewIndex.followUp(new int[]{0,3,2,4,0,1,3},new boolean[]{false,false,true,false,true,false,true},labels,filters));
        assertEquals("",ReviewIndex.followUp(new int[]{1,4},new boolean[]{true,true},labels,filters));
    }
    @Test public void worksheetReferences(){
        var subset=ReviewIndex.search("1, 4–6, 5, ١٢");
        for(int i=1;i<=31;i++)assertEquals(i==1||(i>=4&&i<=6)||i==12,subset.test(i,""));
        assertTrue(ReviewIndex.matches("٢، ٤ - ٨",7,""));
        assertTrue(ReviewIndex.matches("1、3，5",3,""));
        assertTrue(ReviewIndex.matches("2-2147483647",31,""));
        for(String bad:new String[]{"1,","1,,2","1,4-2","1,0","1,2--4","1,2147483648"})
            assertFalse(ReviewIndex.matches(bad,1,""));
        assertTrue(ReviewIndex.matches("2FA",7,"Use 2FA"));
    }
    @Test public void search(){
        assertTrue(ReviewIndex.matches("  gestio ",2,"GESTIÓ de permisos"));
        assertTrue(ReviewIndex.matches("١٢",12,"Test"));
        assertFalse(ReviewIndex.matches("1",12,"Test"));
        assertTrue(ReviewIndex.matches("2fa",2,"2FA"));
        assertTrue(ReviewIndex.matches("",4,"Test"));
        assertTrue(ReviewIndex.matches("permisos   gestio",2,"Gestió de permisos"));
        assertFalse(ReviewIndex.matches("permisos xarxa",2,"Gestió de permisos"));
        assertTrue(ReviewIndex.matches("权限　访问",1,"访问权限"));
        assertTrue(ReviewIndex.matches("访问",1,"访问权限"));
    }
    @Test public void filterMatrix(){
        String[] empty={"01234","0","123","23","4","","1234","01234",""};
        String[] noted={"01234","0","","23","","0","0","023",""};
        for(int f=0;f<ReviewIndex.FILTERS;f++)for(int s=0;s<5;s++){
            for(boolean note:new boolean[]{false,true}){
                assertEquals(f==ReviewIndex.MARKED||f==ReviewIndex.FOLLOW_UP||ReviewIndex.includes(f,s,note,false),ReviewIndex.includes(f,s,note,true));
            }
            assertEquals(empty[f].contains(""+s),ReviewIndex.includes(f,s,false));
            assertEquals(noted[f].contains(""+s),ReviewIndex.includes(f,s,true));
        }
    }
}
