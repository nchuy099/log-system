package com.example.logingest.metrics;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class StatsLogger {

    private static final Logger log = LoggerFactory.getLogger(StatsLogger.class);

    private final LogMetrics metrics;

    public StatsLogger(LogMetrics metrics) {
        this.metrics = metrics;
    }

    @Scheduled(fixedDelay = 5_000L, initialDelay = 5_000L)
    public void logStats() {
        OperationalStatsSnapshot stats = metrics.snapshot();
        log.info(
            "[STATS] received={} inserted={} rejected={} dropped={} queueSize={} dispatchQueueSize={} receiveTps={} insertTps={} avgBatchSize={}",
            stats.receivedTotal(),
            stats.insertedTotal(),
            stats.rejectedTotal(),
            stats.droppedTotal(),
            stats.queueSize(),
            stats.dispatchQueueSize(),
            stats.currentReceiveTps(),
            stats.currentInsertTps(),
            Math.round(stats.avgBatchSize())
        );
    }
}
