// SPDX-License-Identifier: Apache-2.0
package org.itsecq.android;

import org.junit.Test;
import static org.junit.Assert.*;

public class FeedRefreshPolicyTest {
    private final FeedRefreshPolicy policy=new FeedRefreshPolicy();

    @Test public void offlineStartupAndReconnect(){
        policy.start();
        assertFalse(policy.begin(0,false,false,false));
        assertFalse(policy.begin(10,true,false,false));
        assertTrue(policy.offline());assertFalse(policy.attempted());assertFalse(policy.busy());
        assertTrue(policy.begin(20,false,true,false));
        assertFalse(policy.offline());assertFalse(policy.begin(21,true,true,false));
        assertFalse(policy.finish(true));
        assertFalse(policy.begin(22,false,true,false));
        assertTrue(policy.begin(60_020,false,true,false));
    }

    @Test public void noBackgroundRetryOrLostDeferredWork(){
        policy.start();assertTrue(policy.begin(100,false,true,false));
        policy.disconnected();policy.stop();assertFalse(policy.finish(true));
        assertFalse(policy.begin(101,true,true,false));
        policy.start();assertTrue(policy.begin(102,false,true,false));
        assertFalse(policy.finish(true));
    }

    @Test public void retryOnceAfterInFlightLoss(){
        policy.start();assertTrue(policy.begin(0,false,true,false));
        policy.disconnected();assertFalse(policy.begin(1,false,true,false));
        assertTrue(policy.finish(true));
        assertTrue(policy.begin(2,false,true,false));
        assertFalse(policy.finish(true));
        assertTrue(policy.begin(3,true,true,false));
    }

    @Test public void noInterferenceWithActiveAudit(){
        policy.start();policy.disconnected();
        assertFalse(policy.begin(0,true,true,true));
        assertFalse(policy.begin(1,false,true,true));assertTrue(policy.offline());
        assertTrue(policy.begin(2,false,true,false));
        assertFalse(policy.finish(false));assertTrue(policy.offline());
    }
}
