package com.example.logproducer;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.LongAdder;

final class Metrics {
    static final Duration TPS_SAMPLE_INTERVAL = Duration.ofSeconds(5);

    private final LongAdder sentTotal = new LongAdder();
    private final LongAdder sentSuccess = new LongAdder();
    private final LongAdder sentFailed = new LongAdder();
    private final LongAdder latencyNanos = new LongAdder();
    private final AtomicLong lastTotal = new AtomicLong();
    private final AtomicLong lastSampleAtNanos = new AtomicLong();
    private final AtomicLong currentTps = new AtomicLong();

    void recordSuccess(long latencyNanosValue) {
        sentTotal.increment();
        sentSuccess.increment();
        latencyNanos.add(latencyNanosValue);
    }

    void recordFailure(long latencyNanosValue) {
        sentTotal.increment();
        sentFailed.increment();
        latencyNanos.add(latencyNanosValue);
    }

    void updateTps() {
        long nowNanos = System.nanoTime();
        long total = sentTotal.sum();
        long previousSample = lastSampleAtNanos.getAndSet(nowNanos);
        long previousTotal = lastTotal.getAndSet(total);
        if (previousSample == 0L) {
            currentTps.set(0L);
            return;
        }

        long elapsed = nowNanos - previousSample;
        if (elapsed <= 0L) {
            currentTps.set(0L);
            return;
        }

        double intervalTps = (total - previousTotal) * 1_000_000_000.0 / elapsed;
        currentTps.set(Math.round(intervalTps));
    }

    Snapshot snapshot() {
        long total = sentTotal.sum();
        double averageLatencyMs = 0.0;
        if (total > 0) {
            averageLatencyMs = latencyNanos.sum() / (double) total / 1_000_000.0;
        }
        return new Snapshot(
            total,
            sentSuccess.sum(),
            sentFailed.sum(),
            currentTps.get(),
            averageLatencyMs
        );
    }

    record Snapshot(long sentTotal, long sentSuccess, long sentFailed, long currentTps, double averageLatencyMs) {
        @Override
        public String toString() {
            return String.format(
                "[PRODUCER] sentTotal=%d sentSuccess=%d sentFailed=%d currentTps=%d averageLatencyMs=%.2f",
                sentTotal,
                sentSuccess,
                sentFailed,
                currentTps,
                averageLatencyMs
            );
        }
    }
}
