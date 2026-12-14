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
}
