package com.example.async;
import java.util.concurrent.atomic.AtomicLong;

public class RequestCoordinator {
    private final AtomicLong counter = new AtomicLong(0);
    public long increment() {
        return counter.incrementAndGet();
    }
    public long getCounter() {
        return counter.get();
    }

    public boolean isLatestRequest(long currentRequestId) {
        return currentRequestId == counter.get();
    }
}
