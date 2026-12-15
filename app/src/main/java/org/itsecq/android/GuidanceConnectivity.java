// SPDX-License-Identifier: Apache-2.0
package org.itsecq.android;

/** Pure connectivity policy for sequential defensive AI guidance. */
final class GuidanceConnectivity {
    private GuidanceConnectivity(){}
    static boolean blocksRequest(boolean cloud,boolean validatedInternet){
        return cloud&&!validatedInternet;
    }
    static boolean pauseAfterChange(boolean paused,boolean cloud,boolean restored,
                                    boolean stopped,boolean unfinished,boolean validatedInternet){
        // Reconnection never clears an existing pause or authorizes a replay.
        return paused||(!restored&&!stopped&&unfinished&&blocksRequest(cloud,validatedInternet));
    }
}
