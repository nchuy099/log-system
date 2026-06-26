package com.example.logingest.service;

import com.example.logingest.config.IngestProperties;
import com.example.logingest.metrics.LogMetrics;
import com.example.logingest.queue.LogQueue;
import com.example.logingest.repository.LogRepository;
import com.example.logingest.worker.BatchDispatchConsumer;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import java.time.Duration;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import org.springframework.stereotype.Component;

@Component
public class WorkerManager {

    private final IngestProperties properties;
    private final LogQueue queue;
    private final LogRepository repository;
    private final LogMetrics metrics;
    private final DeadLetterService deadLetterService;
    private final ExecutorService consumerExecutor;
    private final ThreadPoolExecutor executionExecutor;
    private BatchDispatchConsumer consumer;

    public WorkerManager(
        IngestProperties properties,
        LogQueue queue,
        LogRepository repository,
        LogMetrics metrics,
        DeadLetterService deadLetterService
    ) {
        this.properties = properties;
        this.queue = queue;
        this.repository = repository;
        this.metrics = metrics;
        this.deadLetterService = deadLetterService;
        this.consumerExecutor = Executors.newSingleThreadExecutor();
        this.executionExecutor = new ThreadPoolExecutor(
            properties.getWorkerCount(),
            properties.getWorkerCount(),
            0L,
            TimeUnit.MILLISECONDS,
            new ArrayBlockingQueue<>(properties.getDispatchQueueCapacity()),
            (runnable, executor) -> {
                if (executor.isShutdown()) {
                    throw new RejectedExecutionException("Execution pool is shut down");
                }
                try {
                    executor.getQueue().put(runnable);
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    throw new RejectedExecutionException("Interrupted while waiting for execution slot", exception);
                }
            }
        );
        this.executionExecutor.prestartAllCoreThreads();
    }

    @PostConstruct
    private void startWorkers() {
        consumer = new BatchDispatchConsumer(
            queue,
            executionExecutor,
            repository,
            metrics,
            deadLetterService,
            properties.getBatchSize(),
            Duration.ofMillis(properties.getFlushIntervalMs()),
            properties.getRetryMaxRetries(),
            Duration.ofMillis(properties.getRetryBaseDelayMs())
        );
        consumerExecutor.submit(consumer);
        metrics.setRunningWorkers(properties.getWorkerCount());
        metrics.setDispatchQueueSize(executionExecutor.getQueue().size());
    }

    @PreDestroy
    public void shutdown() {
        if (consumer != null) {
            consumer.stop();
        }
        consumerExecutor.shutdown();
        try {
            if (!consumerExecutor.awaitTermination(properties.getShutdownDrainTimeoutSeconds(), TimeUnit.SECONDS)) {
                consumerExecutor.shutdownNow();
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            consumerExecutor.shutdownNow();
        }

        executionExecutor.shutdown();
        try {
            if (!executionExecutor.awaitTermination(properties.getShutdownDrainTimeoutSeconds(), TimeUnit.SECONDS)) {
                executionExecutor.shutdownNow();
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            executionExecutor.shutdownNow();
        }
        metrics.setRunningWorkers(0);
        metrics.setQueueSize(queue.size());
        metrics.setDispatchQueueSize(executionExecutor.getQueue().size());
    }
}
