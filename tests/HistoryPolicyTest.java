// SPDX-License-Identifier: Apache-2.0
package org.itsecq.android;
public final class HistoryPolicyTest {
    private static void check(boolean ok){if(!ok)throw new AssertionError();}
    public static void main(String[] args){
        check(HistoryPolicy.fits("a".repeat(HistoryPolicy.MAX_BYTES)));
        check(!HistoryPolicy.fits("a".repeat(HistoryPolicy.MAX_BYTES+1)));
        check(!HistoryPolicy.fits("中".repeat(HistoryPolicy.MAX_BYTES/3+1)));
        check(HistoryPolicy.advisory("GHSA-abcd-efgh-ijkl")&&!HistoryPolicy.advisory("../bad"));
        check(HistoryPolicy.cve("CVE-2025-12345")&&!HistoryPolicy.cve("CVE-2025-123"));
        check(HistoryPolicy.unit(0)&&HistoryPolicy.unit(1)&&!HistoryPolicy.unit(Double.NaN)&&!HistoryPolicy.unit(1.1));
        check(HistoryPolicy.state(3)&&!HistoryPolicy.state(4));
        check(HistoryPolicy.timestamp("2026-01-01T00:00:00Z")&&!HistoryPolicy.timestamp("unknown"));
    }
}
