// SPDX-License-Identifier: Apache-2.0
package org.itsecq.android;

import java.util.function.BooleanSupplier;

/** A foreground run waits between requests, never replays a completed request. */
final class AuditNetworkGate {
    private boolean stopped,paused;
    synchronized void setPaused(boolean value){paused=value;notifyAll();}
    synchronized void stop(){stopped=true;notifyAll();}
    synchronized void changed(){notifyAll();}
    interface Request<T>{T run()throws Exception;}
    /** Retry once only after an observed offline transport failure. */
    <T> T query(BooleanSupplier online,Request<T> request)throws Exception{
        if(!await(online))throw new java.io.InterruptedIOException();
        try{return request.run();}
        catch(java.io.IOException failure){
            if(cancelled())throw new java.io.InterruptedIOException();
            if(online.getAsBoolean()){
                if(cancelled())throw new java.io.InterruptedIOException();
                throw failure;
            }
            if(!await(online))throw new java.io.InterruptedIOException();
            return request.run();
        }
    }
    private synchronized boolean cancelled(){return stopped||Thread.currentThread().isInterrupted();}
    synchronized boolean await(BooleanSupplier online){
        while(!stopped&&!Thread.currentThread().isInterrupted()){
            if(!paused&&online.getAsBoolean())return true;
            try{wait(1000);}catch(InterruptedException e){Thread.currentThread().interrupt();stopped=true;}
        }
        return false;
    }
}
