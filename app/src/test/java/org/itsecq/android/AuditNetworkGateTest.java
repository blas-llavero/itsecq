// SPDX-License-Identifier: Apache-2.0
package org.itsecq.android;
import org.junit.Test;
import static org.junit.Assert.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

public class AuditNetworkGateTest {
    @Test public void reconnectAndPause()throws Exception{
        AuditNetworkGate gate=new AuditNetworkGate();
        AtomicBoolean online=new AtomicBoolean(false);
        ExecutorService worker=Executors.newSingleThreadExecutor();
        try{
            Future<Boolean> result=worker.submit(()->gate.await(online::get));
            try{result.get(100,TimeUnit.MILLISECONDS);fail("Offline request released");}catch(TimeoutException expected){}
            gate.setPaused(true);online.set(true);gate.changed();
            try{result.get(100,TimeUnit.MILLISECONDS);fail("Paused request released");}catch(TimeoutException expected){}
            gate.setPaused(false);
            assertTrue(result.get(2,TimeUnit.SECONDS));
        }finally{gate.stop();worker.shutdownNow();}
    }
    @Test public void stopReleasesOfflineWait()throws Exception{
        AuditNetworkGate gate=new AuditNetworkGate();
        ExecutorService worker=Executors.newSingleThreadExecutor();
        try{
            Future<Boolean> result=worker.submit(()->gate.await(()->false));
            gate.stop();assertFalse(result.get(2,TimeUnit.SECONDS));
            assertFalse(gate.await(()->true));
        }finally{worker.shutdownNow();}
    }
}
