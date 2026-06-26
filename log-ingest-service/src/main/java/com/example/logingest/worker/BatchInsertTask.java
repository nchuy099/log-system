package com.example.logingest.worker;

import com.example.logingest.metrics.LogMetrics;
import com.example.logingest.model.LogEvent;
import com.example.logingest.queue.LogQueue;
import com.example.logingest.repository.LogRepository;
import com.example.logingest.service.DeadLetterService;
import java.time.Duration;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class BatchInsertTask implements Runnable {

    private static final Logger log = LoggerFactory.getLogger(BatchInsertTask.class);

    private final List<LogEvent> batch;
    private final LogRepository repository;
    private final LogMetrics metrics;
    private final DeadLetterService deadLetterService;
    private final LogQueue queue;
    private final int retryMaxRetries;
    private final Duration baseDelay;

    public BatchInsertTask(
        List<LogEvent> batch,
        LogRepository repository,
        LogMetrics metrics,
        DeadLetterService deadLetterService,
        LogQueue queue,
        int retryMaxRetries,
        Duration baseDelay
    ) {
        this.batch = batch;
        this.repository = repository;
        this.metrics = metrics;
        this.deadLetterService = deadLetterService;
        this.queue = queue;
        this.retryMaxRetries = retryMaxRetries;
        this.baseDelay = baseDelay;
    }

    @Override
    public void run() {
        int attempt = 0;
        while (attempt <= retryMaxRetries) {
            try {
                repository.batchInsert(batch);
                metrics.incrementInserted(batch.size());
                metrics.recordSuccessfulBatch(batch.size());
                metrics.setQueueSize(queue.size());
                return;
            } catch (RuntimeException exception) {
                attempt++;
                metrics.incrementDbErrors();
                if (attempt > retryMaxRetries) {
                    deadLetterService.writeBatch(batch, attempt, exception.getMessage());
                    metrics.incrementDropped(batch.size());
                    metrics.setQueueSize(queue.size());
                    log.error("Dropped batch of {} logs after {} attempts", batch.size(), attempt, exception);
                    return;
                }

                long delayMs = baseDelay.toMillis() * (1L << (attempt - 1));
                log.warn("Batch insert failed on attempt {}, retrying in {} ms", attempt, delayMs, exception);
                try {
                    Thread.sleep(delayMs);
                } catch (InterruptedException interruptedException) {
                    Thread.currentThread().interrupt();
                    throw new RuntimeException("Interrupted while retrying batch insert", interruptedException);
                }
            }
        }
    }
}
