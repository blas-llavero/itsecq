// SPDX-License-Identifier: Apache-2.0
package org.itsecq.android;

import java.io.IOException;
import java.io.InterruptedIOException;
import java.util.concurrent.atomic.AtomicInteger;

public final class BatchLookupMemoTest {
    private static void check(boolean ok) {
        if (!ok) throw new AssertionError("Batch memo");
    }
    public static void main(String[] args) throws Exception {
        AtomicInteger calls = new AtomicInteger();
        BatchLookupMemo<Object> memo = new BatchLookupMemo<>(4);
        BatchLookupMemo.Fetch<Object> fetch = () -> { calls.incrementAndGet(); return new Object(); };
        Object first = memo.get(fetch,"Maven","a:b","1");
        check(first == memo.get(fetch,"Maven","a:b","1") && calls.get()==1);
        check(first != memo.get(fetch,"Maven","a:b","2") && calls.get()==2);
        check(first != memo.get(fetch,"Maven","A:b","1") && calls.get()==3);
        check(first != memo.get(fetch,"npm","a:b","1") && calls.get()==4);
        memo.get(fetch,"new");
        memo.get(fetch,"new");
        check(calls.get()==6); // bounded; no eviction of prior evidence
        BatchLookupMemo<Object> next = new BatchLookupMemo<>(2);
        check(first != next.get(fetch,"Maven","a:b","1") && calls.get()==7);
        try {
            next.get(()->{throw new IOException("Synthetic failure");},"failed");
            throw new AssertionError("Expected failure");
        } catch(IOException expected) {}
        next.get(fetch,"failed");
        check(calls.get()==8);
        Thread.currentThread().interrupt();
        try {
            next.get(fetch,"failed");
            throw new AssertionError("Expected interruption");
        } catch(InterruptedIOException expected) {
            check(Thread.currentThread().isInterrupted() && calls.get()==8);
        } finally {Thread.interrupted();}
        BatchLookupMemo<Object> interrupted = new BatchLookupMemo<>(1);
        try {
            interrupted.get(()->{Thread.currentThread().interrupt();return new Object();},"key");
            throw new AssertionError("Expected interruption");
        } catch(InterruptedIOException expected) {
            check(Thread.currentThread().isInterrupted());
        } finally {Thread.interrupted();}
        interrupted.get(fetch,"key");
        check(calls.get()==9);
        System.out.println("BatchLookupMemoTest passed");
    }
}
