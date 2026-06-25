package com.example.logingest.service;

import com.example.logingest.config.IngestProperties;
import com.example.logingest.metrics.LogMetrics;
import com.example.logingest.queue.LogQueue;
import com.example.logingest.repository.LogRepository;
import com.example.logingest.worker.BatchLogWorker;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.springframework.stereotype.Component;

@Component
public class WorkerManager {

    private final IngestProperties properties;
    private final LogQueue queue;
    private final LogRepository repository;
    private final LogMetrics metrics;
    private final DeadLetterService deadLetterService;
    private final ExecutorService executorService;
    private final List<BatchLogWorker> workers = new ArrayList<>();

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
        this.executorService = Executors.newFixedThreadPool(properties.getWorkerCount());
    }

    @PostConstruct
    private void startWorkers() {
        int workerCount = properties.getWorkerCount();
        for (int index = 0; index < workerCount; index++) {
            BatchLogWorker worker = new BatchLogWorker(
                index,
                queue,
                repository,
                metrics,
                deadLetterService,
                properties.getBatchSize(),
                Duration.ofMillis(properties.getFlushIntervalMs()),
                properties.getRetryMaxRetries(),
                Duration.ofMillis(properties.getRetryBaseDelayMs())
            );
            workers.add(worker);
            executorService.submit(worker);
        }
        metrics.setRunningWorkers(workerCount);
    }

    @PreDestroy
    public void shutdown() {
        workers.forEach(BatchLogWorker::stop);
        executorService.shutdown();
        try {
            if (!executorService.awaitTermination(properties.getShutdownDrainTimeoutSeconds(), TimeUnit.SECONDS)) {
                executorService.shutdownNow();
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            executorService.shutdownNow();
        }
        metrics.setRunningWorkers(0);
        metrics.setQueueSize(queue.size());
    }
}
