package com.example.logingest.worker;

import com.example.logingest.metrics.LogMetrics;
import com.example.logingest.model.LogEvent;
import com.example.logingest.queue.LogQueue;
import com.example.logingest.repository.LogRepository;
import com.example.logingest.service.DeadLetterService;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class BatchLogWorker implements Runnable {

    private static final Logger log = LoggerFactory.getLogger(BatchLogWorker.class);

    private final int workerId;
    private final LogQueue queue;
    private final LogRepository repository;
    private final LogMetrics metrics;
    private final DeadLetterService deadLetterService;
    private final int batchSize;
    private final Duration flushInterval;
    private final int retryMaxRetries;
    private final Duration baseDelay;
    private volatile boolean running = true;

    public BatchLogWorker(
        int workerId,
        LogQueue queue,
        LogRepository repository,
        LogMetrics metrics,
        DeadLetterService deadLetterService,
        int batchSize,
        Duration flushInterval,
        int retryMaxRetries,
        Duration baseDelay
    ) {
        this.workerId = workerId;
        this.queue = queue;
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
                flush(batch);
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                break;
            }
        }
    }

    private void flush(List<LogEvent> batch) throws InterruptedException {
        if (batch.isEmpty()) {
            return;
        }
        int attempt = 0;
        while (attempt <= retryMaxRetries) {
            try {
                repository.batchInsert(batch);
                metrics.incrementInserted(batch.size());
                metrics.recordSuccessfulBatch(batch.size());
                metrics.setQueueSize(queue.size());
                batch.clear();
                return;
            } catch (RuntimeException exception) {
                attempt++;
                metrics.incrementDbErrors();
                if (attempt > retryMaxRetries) {
                    deadLetterService.writeBatch(batch, attempt, exception.getMessage());
                    metrics.incrementDropped(batch.size());
                    log.error("Worker {} dropped batch of {} logs after {} attempts", workerId, batch.size(), attempt, exception);
                    batch.clear();
                    metrics.setQueueSize(queue.size());
                    return;
                }
                long delayMs = baseDelay.toMillis() * (1L << (attempt - 1));
                log.warn("Worker {} batch insert failed on attempt {}, retrying in {} ms", workerId, attempt, delayMs, exception);
                Thread.sleep(delayMs);
            }
        }
    }

    public void stop() {
        this.running = false;
    }
}
