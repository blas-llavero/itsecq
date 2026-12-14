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
    @Test public void retriesOnlyOnceAfterOfflineFailure()throws Exception{
        AuditNetworkGate gate=new AuditNetworkGate();
        AtomicBoolean online=new AtomicBoolean(true);
        java.util.concurrent.atomic.AtomicInteger calls=new java.util.concurrent.atomic.AtomicInteger();
        CountDownLatch failed=new CountDownLatch(1);
        ExecutorService worker=Executors.newSingleThreadExecutor();
        try{
            Future<String> result=worker.submit(()->gate.query(online::get,()->{
                if(calls.incrementAndGet()==1){online.set(false);failed.countDown();throw new java.io.IOException();}
                return "ok";
            }));
            assertTrue(failed.await(2,TimeUnit.SECONDS));
            try{result.get(100,TimeUnit.MILLISECONDS);fail("Offline retry released");}catch(TimeoutException expected){}
            online.set(true);gate.changed();
            assertEquals("ok",result.get(2,TimeUnit.SECONDS));assertEquals(2,calls.get());
            try{gate.query(()->true,()->{calls.incrementAndGet();throw new java.io.IOException();});fail("Expected failure");}catch(java.io.IOException expected){}
            assertEquals(3,calls.get());
        }finally{gate.stop();worker.shutdownNow();}
    }
}
