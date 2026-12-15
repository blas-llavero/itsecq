// SPDX-License-Identifier: Apache-2.0
package org.itsecq.android;

import org.junit.Test;
import static org.junit.Assert.*;

public class GuidanceRowsTest {
    private final String[] answers={"prior",null,null};
    private final String[] models={"model-a",null,null};
    private final String[] dates={"2026-01-01T00:00:00Z",null,null};
    private boolean append(java.util.function.IntPredicate fits){
        return GuidanceRows.append(answers,models,dates,1,1,"new","model-b","2026-01-02T00:00:00Z",fits);
    }
    private void assertPriorOnly(){
        assertArrayEquals(new String[]{"prior",null,null},answers);
        assertArrayEquals(new String[]{"model-a",null,null},models);
        assertArrayEquals(new String[]{"2026-01-01T00:00:00Z",null,null},dates);
    }
    @Test public void rejectedCapacityLeavesPreviousRowsUntouched(){
        assertFalse(append(count->{assertEquals(2,count);assertEquals("new",answers[1]);return false;}));
        assertPriorOnly();
    }
    @Test public void serializationFailureRollsBackCandidate(){
        try{append(count->{throw new IllegalStateException("synthetic serialization failure");});fail("Expected failure");}
        catch(IllegalStateException expected){assertPriorOnly();}
    }
    @Test public void retryAfterFailureCommitsExactlyOneRow(){
        assertFalse(append(count->false));
        assertTrue(append(count->count==2));
        assertArrayEquals(new String[]{"prior","new",null},answers);
        assertArrayEquals(new String[]{"model-a","model-b",null},models);
        assertArrayEquals(new String[]{"2026-01-01T00:00:00Z","2026-01-02T00:00:00Z",null},dates);
        assertFalse(append(count->{fail("Duplicate must not be evaluated");return true;}));
    }
    @Test public void staleIndexDoesNotOverwritePriorResult(){
        assertFalse(GuidanceRows.append(answers,models,dates,1,0,"replacement","model-b","date",count->true));
        assertPriorOnly();
    }
}
