package com.example.logingest.service;

import com.example.logingest.config.IngestProperties;
import com.example.logingest.metrics.LogMetrics;
import com.example.logingest.metrics.OperationalStatsSnapshot;
import com.example.logingest.model.LogEvent;
import com.example.logingest.queue.LogQueue;
import org.springframework.stereotype.Service;

@Service
public class LogIngestionService {

    private final LogQueue queue;
    private final LogMetrics metrics;

    public LogIngestionService(
        LogQueue queue,
        LogMetrics metrics,
        IngestProperties properties
    ) {
        this.queue = queue;
        this.metrics = metrics;
        this.metrics.setQueueCapacity(properties.getQueueCapacity());
        this.metrics.initializeTpsWindow();
    }

    public boolean enqueue(LogEvent event) {
        metrics.incrementReceived();
        boolean accepted = queue.offer(event);
        if (!accepted) {
            metrics.incrementRejected();
        }
        metrics.setQueueSize(queue.size());
        return accepted;
    }

    public int queueSize() {
        return queue.size();
    }

    public OperationalStatsSnapshot stats() {
        return metrics.snapshot();
    }
}
