package com.example.logingest.worker;

import com.example.logingest.metrics.LogMetrics;
import com.example.logingest.model.LogEvent;
import com.example.logingest.queue.LogQueue;
import com.example.logingest.repository.LogRepository;
import com.example.logingest.service.DeadLetterService;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

public class BatchDispatchConsumer implements Runnable {

    private final LogQueue queue;
    private final ThreadPoolExecutor executionExecutor;
    private final LogRepository repository;
    private final LogMetrics metrics;
    private final DeadLetterService deadLetterService;
    private final int batchSize;
    private final Duration flushInterval;
    private final int retryMaxRetries;
    private final Duration baseDelay;
    private volatile boolean running = true;

    public BatchDispatchConsumer(
        LogQueue queue,
        ThreadPoolExecutor executionExecutor,
        LogRepository repository,
        LogMetrics metrics,
        DeadLetterService deadLetterService,
        int batchSize,
        Duration flushInterval,
        int retryMaxRetries,
        Duration baseDelay
    ) {
        this.queue = queue;
        this.executionExecutor = executionExecutor;
        this.repository = repository;
        this.metrics = metrics;
        this.deadLetterService = deadLetterService;
        this.batchSize = batchSize;
        this.flushInterval = flushInterval;
        this.retryMaxRetries = retryMaxRetries;
        this.baseDelay = baseDelay;
    }

    @Override
    public void run() {
        List<LogEvent> batch = new ArrayList<>(batchSize);
        while (running || queue.size() > 0) {
            try {
                LogEvent first = queue.poll(flushInterval.toMillis(), TimeUnit.MILLISECONDS);
                if (first == null) {
                    continue;
                }

                batch.add(first);
                long deadlineNanos = System.nanoTime() + flushInterval.toNanos();
                while (batch.size() < batchSize) {
                    queue.drainTo(batch, batchSize - batch.size());
                    if (batch.size() >= batchSize) {
                        break;
                    }

                    long remainingNanos = deadlineNanos - System.nanoTime();
                    if (remainingNanos <= 0) {
                        break;
                    }

                    LogEvent next = queue.poll(remainingNanos, TimeUnit.NANOSECONDS);
                    if (next == null) {
                        break;
                    }
                    batch.add(next);
                }

                dispatch(batch);
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                break;
            }
        }
    }

    private void dispatch(List<LogEvent> batch) {
        if (batch.isEmpty()) {
            return;
        }

        List<LogEvent> batchToInsert = new ArrayList<>(batch);
        executionExecutor.execute(
            new BatchInsertTask(
                batchToInsert,
                repository,
                metrics,
                deadLetterService,
                queue,
                retryMaxRetries,
                baseDelay
            )
        );
        batch.clear();
        metrics.setQueueSize(queue.size());
        metrics.setDispatchQueueSize(executionExecutor.getQueue().size());
    }

    public void stop() {
        this.running = false;
    }
}
