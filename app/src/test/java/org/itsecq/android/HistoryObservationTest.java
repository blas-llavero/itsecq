// SPDX-License-Identifier: Apache-2.0
package org.itsecq.android;
import org.junit.Test;
import static org.junit.Assert.*;
public class HistoryObservationTest {
    @Test public void zeroIsNotAnObservationWhenUnavailable(){
        assertEquals("—",HistoryPolicy.observedCount(0,0));
        assertEquals("—",HistoryPolicy.observedCount(2,0));
        assertEquals("0",HistoryPolicy.observedCount(1,0));
        assertEquals("0",HistoryPolicy.observedCount(3,0));
        assertEquals("7",HistoryPolicy.observedCount(3,7));
        assertEquals("—",HistoryPolicy.observedCount(2,7));
    }
    @Test public void persistedCountsMustMatchSourceState(){
        assertTrue(HistoryPolicy.consistentCount(0,0));
        assertTrue(HistoryPolicy.consistentCount(2,0));
        assertTrue(HistoryPolicy.consistentCount(1,0));
        assertTrue(HistoryPolicy.consistentCount(3,7));
        assertFalse(HistoryPolicy.consistentCount(0,7));
        assertFalse(HistoryPolicy.consistentCount(2,7));
        assertFalse(HistoryPolicy.consistentCount(3,101));
        assertFalse(HistoryPolicy.consistentCount(1,-1));
        assertFalse(HistoryPolicy.consistentCount(4,0));
    }
    @Test public void observationDatesRespectRunAndState(){
        String start="2026-12-14T10:00:00Z",end="2026-12-14T10:10:00Z";
        assertTrue(HistoryPolicy.chronological(start,end));
        assertFalse(HistoryPolicy.chronological(end,start));
        assertFalse(HistoryPolicy.chronological("invalid",end));
        assertTrue(HistoryPolicy.observationTime(1,"2026-12-14T09:55:00Z",end));
        assertTrue(HistoryPolicy.observationTime(3,end,end));
        assertFalse(HistoryPolicy.observationTime(1,"2026-12-14T10:11:00Z",end));
        assertFalse(HistoryPolicy.observationTime(1,"",end));
        assertTrue(HistoryPolicy.observationTime(2,"",end));
        assertFalse(HistoryPolicy.observationTime(2,start,end));
        assertTrue(HistoryPolicy.observationTime(0,"",end));
        assertFalse(HistoryPolicy.observationTime(0,start,end));
    }
}
