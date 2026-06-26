package com.example.logingest.metrics;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.logingest.config.IngestProperties;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class StatsLoggerTest {

    @TempDir
    Path tempDir;

    @Test
    void shouldWriteCsvWhenConfigured() throws Exception {
        IngestProperties properties = new IngestProperties();
        properties.setStatsCsvPath(tempDir.resolve("ingest-stats.csv").toString());
        LogMetrics metrics = new LogMetrics();
        metrics.setQueueCapacity(100);
        metrics.setQueueSize(7);
        metrics.incrementReceived();
        metrics.incrementInserted(3);
        metrics.incrementRejected();
        metrics.incrementDropped(2);
        metrics.recordSuccessfulBatch(3);
        metrics.initializeTpsWindow();

        StatsLogger logger = new StatsLogger(metrics, properties);

        logger.logStats();
        logger.logFinalStats();

        Path csvPath = tempDir.resolve("ingest-stats.csv");
        assertThat(Files.readAllLines(csvPath)).hasSize(3);
        assertThat(Files.readAllLines(csvPath).get(0))
            .isEqualTo("timestamp,sampleType,received,inserted,rejected,dropped,queueSize,receiveTps,insertTps,avgBatchSize");
        assertThat(Files.readAllLines(csvPath).get(1)).contains(",interval,1,3,1,2,7,0,0,3.000");
        assertThat(Files.readAllLines(csvPath).get(2)).contains(",shutdown,1,3,1,2,7,0,0,3.000");
    }

    @Test
    void shouldSkipCsvWhenNotConfigured() {
        IngestProperties properties = new IngestProperties();
        LogMetrics metrics = new LogMetrics();
        StatsLogger logger = new StatsLogger(metrics, properties);

        logger.logStats();
        logger.logFinalStats();
    }
}
