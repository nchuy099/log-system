package com.example.logingest.metrics;

import com.example.logingest.config.IngestProperties;
import jakarta.annotation.PreDestroy;
import java.io.IOException;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class StatsLogger {

    private static final Logger log = LoggerFactory.getLogger(StatsLogger.class);

    private final LogMetrics metrics;
    private final StatsCsvWriter statsCsvWriter;

    public StatsLogger(LogMetrics metrics, IngestProperties properties) {
        this.metrics = metrics;
        this.statsCsvWriter = createStatsCsvWriter(properties);
    }

    @Scheduled(fixedDelay = 5_000L, initialDelay = 5_000L)
    public void logStats() {
        OperationalStatsSnapshot stats = metrics.snapshot();
        log.info(
            "[STATS] received={} inserted={} rejected={} dropped={} queueSize={} receiveTps={} insertTps={} avgBatchSize={}",
            stats.receivedTotal(),
            stats.insertedTotal(),
            stats.rejectedTotal(),
            stats.droppedTotal(),
            stats.queueSize(),
            stats.currentReceiveTps(),
            stats.currentInsertTps(),
            Math.round(stats.avgBatchSize())
        );
        writeStats("interval", stats);
    }

    @PreDestroy
    public void logFinalStats() {
        OperationalStatsSnapshot stats = metrics.snapshot();
        writeStats("shutdown", stats);
        closeWriter();
    }

    private void writeStats(String sampleType, OperationalStatsSnapshot stats) {
        if (statsCsvWriter != null) {
            statsCsvWriter.writeSnapshot(Instant.now(), sampleType, stats);
        }
    }

    private StatsCsvWriter createStatsCsvWriter(IngestProperties properties) {
        String statsCsvPath = properties.getStatsCsvPath();
        if (statsCsvPath == null || statsCsvPath.isBlank()) {
            return null;
        }

        try {
            return new StatsCsvWriter(statsCsvPath);
        } catch (IOException exception) {
            throw new IllegalStateException("cannot open ingestion stats csv file: " + exception.getMessage(), exception);
        }
    }

    private void closeWriter() {
        if (statsCsvWriter == null) {
            return;
        }
        try {
            statsCsvWriter.close();
        } catch (IOException exception) {
            throw new IllegalStateException("failed to close ingestion stats csv", exception);
        }
    }
}
