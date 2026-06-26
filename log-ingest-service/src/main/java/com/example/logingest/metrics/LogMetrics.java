package com.example.logingest.metrics;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.LongAdder;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class LogMetrics {

    private static final int TPS_WINDOW_SECONDS = 5;

    private final LongAdder receivedTotal = new LongAdder();
    private final LongAdder insertedTotal = new LongAdder();
    private final LongAdder rejectedTotal = new LongAdder();
    private final LongAdder droppedTotal = new LongAdder();
    private final LongAdder dbErrorTotal = new LongAdder();
    private final LongAdder successfulBatchCount = new LongAdder();
    private final LongAdder successfulBatchSizeSum = new LongAdder();
    private final AtomicLong queueSize = new AtomicLong();
    private final AtomicLong dispatchQueueSize = new AtomicLong();
    private final AtomicLong queueCapacity = new AtomicLong();
    private final AtomicLong runningWorkers = new AtomicLong();
    private final AtomicLong currentReceiveTps = new AtomicLong();
    private final AtomicLong currentInsertTps = new AtomicLong();
    private final AtomicLong previousReceivedSnapshot = new AtomicLong();
    private final AtomicLong previousInsertedSnapshot = new AtomicLong();
    private final long[] receivedDeltas = new long[TPS_WINDOW_SECONDS];
    private final long[] insertedDeltas = new long[TPS_WINDOW_SECONDS];
    private int tpsCursor;

    public void setQueueCapacity(int capacity) {
        queueCapacity.set(capacity);
    }

    public void setQueueSize(int size) {
        queueSize.set(size);
    }

    public void setDispatchQueueSize(int size) {
        dispatchQueueSize.set(size);
    }

    public void setRunningWorkers(int count) {
        runningWorkers.set(count);
    }

    public void incrementReceived() {
        receivedTotal.increment();
    }

    public void incrementRejected() {
        rejectedTotal.increment();
    }

    public void incrementDbErrors() {
        dbErrorTotal.increment();
    }

    public void incrementInserted(int count) {
        insertedTotal.add(count);
    }

    public void incrementDropped(int count) {
        droppedTotal.add(count);
    }

    public void recordSuccessfulBatch(int batchSize) {
        successfulBatchCount.increment();
        successfulBatchSizeSum.add(batchSize);
    }

    @Scheduled(fixedRate = 1_000L)
    public synchronized void updateTps() {
        long received = receivedTotal.sum();
        long inserted = insertedTotal.sum();
        receivedDeltas[tpsCursor] = received - previousReceivedSnapshot.getAndSet(received);
        insertedDeltas[tpsCursor] = inserted - previousInsertedSnapshot.getAndSet(inserted);
        tpsCursor = (tpsCursor + 1) % TPS_WINDOW_SECONDS;
        currentReceiveTps.set(Math.round(Arrays.stream(receivedDeltas).average().orElse(0.0)));
        currentInsertTps.set(Math.round(Arrays.stream(insertedDeltas).average().orElse(0.0)));
    }

    public synchronized void initializeTpsWindow() {
        previousReceivedSnapshot.set(receivedTotal.sum());
        previousInsertedSnapshot.set(insertedTotal.sum());
        Arrays.fill(receivedDeltas, 0L);
        Arrays.fill(insertedDeltas, 0L);
        tpsCursor = 0;
    }

    public OperationalStatsSnapshot snapshot() {
        long batchCount = successfulBatchCount.sum();
        double averageBatchSize = batchCount == 0 ? 0.0 : (double) successfulBatchSizeSum.sum() / batchCount;
        return new OperationalStatsSnapshot(
            receivedTotal.sum(),
            insertedTotal.sum(),
            rejectedTotal.sum(),
            droppedTotal.sum(),
            dbErrorTotal.sum(),
            queueSize.get(),
            dispatchQueueSize.get(),
            queueCapacity.get(),
            currentReceiveTps.get(),
            currentInsertTps.get(),
            averageBatchSize,
            runningWorkers.get()
        );
    }
}
