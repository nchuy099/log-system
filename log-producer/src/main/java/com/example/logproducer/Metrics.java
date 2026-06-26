package com.example.logproducer;

import java.time.Duration;
import java.util.Arrays;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.LongAdder;

final class Metrics {
    static final Duration TPS_SAMPLE_INTERVAL = Duration.ofSeconds(5);

    private final LongAdder sentTotal = new LongAdder();
    private final LongAdder sentSuccess = new LongAdder();
    private final LongAdder sentFailed = new LongAdder();
    private final LongAdder latencyNanos = new LongAdder();
    private final ConcurrentLinkedQueue<Long> latencySamplesNanos = new ConcurrentLinkedQueue<>();
    private final AtomicLong lastTotal = new AtomicLong();
    private final AtomicLong lastSampleAtNanos = new AtomicLong();
    private final AtomicLong currentTps = new AtomicLong();

    void recordSuccess(long latencyNanosValue) {
        sentTotal.increment();
        sentSuccess.increment();
        latencyNanos.add(latencyNanosValue);
        latencySamplesNanos.add(latencyNanosValue);
    }

    void recordFailure(long latencyNanosValue) {
        sentTotal.increment();
        sentFailed.increment();
        latencyNanos.add(latencyNanosValue);
        latencySamplesNanos.add(latencyNanosValue);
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
        double[] percentilesMs = percentileLatenciesMs();
        return new Snapshot(
            total,
            sentSuccess.sum(),
            sentFailed.sum(),
            currentTps.get(),
            averageLatencyMs,
            percentilesMs[0],
            percentilesMs[1],
            percentilesMs[2]
        );
    }

    private double[] percentileLatenciesMs() {
        int sampleCount = latencySamplesNanos.size();
        if (sampleCount == 0) {
            return new double[] {0.0, 0.0, 0.0};
        }

        long[] sortedSamples = new long[sampleCount];
        int index = 0;
        for (Long sample : latencySamplesNanos) {
            if (sample != null && index < sortedSamples.length) {
                sortedSamples[index++] = sample;
            }
        }
        if (index == 0) {
            return new double[] {0.0, 0.0, 0.0};
        }

        if (index < sortedSamples.length) {
            sortedSamples = Arrays.copyOf(sortedSamples, index);
        }
        Arrays.sort(sortedSamples);

        return new double[] {
            percentileMs(sortedSamples, 0.50),
            percentileMs(sortedSamples, 0.95),
            percentileMs(sortedSamples, 0.99)
        };
    }

    private double percentileMs(long[] sortedSamples, double percentile) {
        int sampleIndex = (int) Math.ceil(percentile * sortedSamples.length) - 1;
        int boundedIndex = Math.max(0, Math.min(sampleIndex, sortedSamples.length - 1));
        return sortedSamples[boundedIndex] / 1_000_000.0;
    }

    record Snapshot(
        long sentTotal,
        long sentSuccess,
        long sentFailed,
        long currentTps,
        double averageLatencyMs,
        double p50LatencyMs,
        double p95LatencyMs,
        double p99LatencyMs
    ) {
        @Override
        public String toString() {
            return String.format(
                "[PRODUCER] sentTotal=%d sentSuccess=%d sentFailed=%d currentTps=%d averageLatency=%.2fms p50=%.2fms p95=%.2fms p99=%.2fms",
                sentTotal,
                sentSuccess,
                sentFailed,
                currentTps,
                averageLatencyMs,
                p50LatencyMs,
                p95LatencyMs,
                p99LatencyMs
            );
        }
    }
}
