// SPDX-License-Identifier: Apache-2.0
package org.itsecq.android;

import org.junit.Test;
import static org.junit.Assert.*;

public class ReportSearchTest {
    @Test public void offsetsAndNavigation(){
        ReportSearch s=new ReportSearch("🔎Àrea àrea 中文 [a]*");
        s.find("àREA");
        assertEquals(2,s.count());assertEquals(2,s.start());assertEquals(6,s.end());
        s.move(-1);assertEquals(1,s.current());
        s.move(1);s.move(1);assertEquals(7,s.start());assertEquals(2,s.current());
        s.move(-1);assertEquals(1,s.current());
        s.find("[a]*");assertEquals(1,s.count());
        s.find("中文");assertEquals(12,s.start());
        s.find("area");assertEquals(0,s.count());
        s.find("");assertEquals(-1,s.start());assertEquals(0,s.current());
    }
    @Test public void repeated(){
        ReportSearch s=new ReportSearch("aaaabaaaa");
        s.find("aaab");assertEquals(1,s.start());
        s.find("aa");assertEquals(4,s.count());
        s.find("aaaabaaaaa");assertEquals(0,s.count());
    }
}
