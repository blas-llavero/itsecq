// SPDX-License-Identifier: Apache-2.0
package org.itsecq.android;

import java.util.function.BooleanSupplier;

/** A foreground run waits between requests, never replays a completed request. */
final class AuditNetworkGate {
    private boolean stopped,paused;
    synchronized void setPaused(boolean value){paused=value;notifyAll();}
    synchronized void stop(){stopped=true;notifyAll();}
    synchronized void changed(){notifyAll();}
    synchronized boolean await(BooleanSupplier online){
        while(!stopped&&!Thread.currentThread().isInterrupted()){
            if(!paused&&online.getAsBoolean())return true;
            try{wait(1000);}catch(InterruptedException e){Thread.currentThread().interrupt();stopped=true;}
        }
        return false;
    }
}
