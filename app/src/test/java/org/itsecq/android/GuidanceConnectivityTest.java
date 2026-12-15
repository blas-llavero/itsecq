// SPDX-License-Identifier: Apache-2.0
package org.itsecq.android;

import org.junit.Test;
import static org.junit.Assert.*;

public class GuidanceConnectivityTest {
    @Test public void cloudRequiresValidatedInternetButLocalDoesNot(){
        assertTrue(GuidanceConnectivity.blocksRequest(true,false));
        assertFalse(GuidanceConnectivity.blocksRequest(true,true));
        assertFalse(GuidanceConnectivity.blocksRequest(false,false));
        assertFalse(GuidanceConnectivity.blocksRequest(false,true));
    }
    @Test public void lossPausesUnfinishedCloudAndRecoveryNeverResumes(){
        boolean paused=GuidanceConnectivity.pauseAfterChange(false,true,false,false,true,false);
        assertTrue(paused);
        assertTrue(GuidanceConnectivity.pauseAfterChange(paused,true,false,false,true,true));
        assertFalse(GuidanceConnectivity.pauseAfterChange(false,true,false,false,true,true));
    }
    @Test public void localRestoredStoppedAndCompleteRunsAreNotNewlyPaused(){
        assertFalse(GuidanceConnectivity.pauseAfterChange(false,false,false,false,true,false));
        assertFalse(GuidanceConnectivity.pauseAfterChange(false,true,true,false,true,false));
        assertFalse(GuidanceConnectivity.pauseAfterChange(false,true,false,true,true,false));
        assertFalse(GuidanceConnectivity.pauseAfterChange(false,true,false,false,false,false));
        assertTrue(GuidanceConnectivity.pauseAfterChange(true,false,false,false,true,true));
    }
}
