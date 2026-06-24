package com.example.logingest.service;

import com.example.logingest.config.IngestProperties;
import com.example.logingest.metrics.LogMetrics;
import com.example.logingest.model.LogEvent;
import com.example.logingest.model.StatsResponse;
import com.example.logingest.queue.LogQueue;
import org.springframework.stereotype.Service;

@Service
public class LogIngestionService {

    private final LogQueue queue;
    private final LogMetrics metrics;
    private final StatsAggregationService statsAggregationService;

    public LogIngestionService(
        LogQueue queue,
        LogMetrics metrics,
        IngestProperties properties,
        StatsAggregationService statsAggregationService
    ) {
        this.queue = queue;
        this.metrics = metrics;
        this.statsAggregationService = statsAggregationService;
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

    public StatsResponse currentStats() {
        return statsAggregationService.latestStats();
    }
}
