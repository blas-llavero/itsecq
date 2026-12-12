// SPDX-License-Identifier: Apache-2.0
package org.itsecq.android;

import java.io.InterruptedIOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Worker-local memo of successful source observations, never shared across audits. */
final class BatchLookupMemo<T> {
    interface Fetch<T> { T get() throws Exception; }
    private final Map<List<String>, T> values = new HashMap<>();
    private final int limit;
    BatchLookupMemo(int limit) {
        if (limit < 1 || limit > 100) throw new IllegalArgumentException("Limit");
        this.limit = limit;
    }
    T get(Fetch<T> fetch, String... coordinates) throws Exception {
        if (Thread.currentThread().isInterrupted()) throw new InterruptedIOException();
        if (coordinates.length < 1 || coordinates.length > 3) throw new IllegalArgumentException("Coordinates");
        List<String> key = Collections.unmodifiableList(new ArrayList<>(Arrays.asList(coordinates)));
        for (String value : key) Objects.requireNonNull(value);
        T existing = values.get(key);
        if (existing != null) return existing;
        T observed = Objects.requireNonNull(fetch.get());
        if (Thread.currentThread().isInterrupted()) throw new InterruptedIOException();
        // Full or partial successful responses retain their original provenance.
        // Exceptions are not cached as observations or treated as empty results.
        if (values.size() < limit) values.put(key, observed);
        return observed;
    }
}
