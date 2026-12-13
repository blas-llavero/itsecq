// SPDX-License-Identifier: Apache-2.0
package org.itsecq.android;

/** Main-thread scheduling for public startup feeds only. Never schedules an audit. */
final class FeedRefreshPolicy {
    private static final long COALESCE_MS=60_000L;
    private long startedAt=-1;
    private boolean offline,busy,foreground;

    void start(){foreground=true;}
    void stop(){foreground=false;}
    boolean busy(){return busy;}
    boolean offline(){return offline;}
    boolean attempted(){return startedAt>=0;}
    void disconnected(){offline=true;}

    boolean begin(long now,boolean manual,boolean online,boolean auditing){
        if(!foreground||busy||auditing)return false;
        if(!online){offline=true;return false;}
        if(!manual&&!offline&&attempted()&&now-startedAt<COALESCE_MS)return false;
        offline=false;busy=true;startedAt=now;return true;
    }

    /** Preserve a deferred retry across background completion and foreground return. */
    boolean finish(boolean online){
        busy=false;
        if(!online)offline=true;
        return foreground&&offline&&online;
    }
}
