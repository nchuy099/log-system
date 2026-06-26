package com.example.logingest.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;

class IngestPropertiesTest {

    @Test
    void shouldBindDeadLetterPath() {
        MapConfigurationPropertySource source = new MapConfigurationPropertySource();
        source.put("ingest.dead-letter-path", "runtime/failed-logs.ndjson");
        source.put("ingest.queue-capacity", "100");
        source.put("ingest.worker-count", "3");
        source.put("ingest.batch-size", "1000");
        source.put("ingest.flush-interval-ms", "1000");
        source.put("ingest.retry-max-retries", "3");
        source.put("ingest.retry-base-delay-ms", "1000");
        source.put("ingest.shutdown-drain-timeout-seconds", "30");
        source.put("ingest.stats-csv-path", "runtime/ingest-stats.csv");

        IngestProperties properties = new Binder(source)
            .bind("ingest", IngestProperties.class)
            .orElseThrow(() -> new AssertionError("expected ingest properties to bind"));

        assertThat(properties.getDeadLetterPath()).isEqualTo("runtime/failed-logs.ndjson");
        assertThat(properties.getQueueCapacity()).isEqualTo(100);
        assertThat(properties.getWorkerCount()).isEqualTo(3);
        assertThat(properties.getBatchSize()).isEqualTo(1000);
        assertThat(properties.getFlushIntervalMs()).isEqualTo(1000);
        assertThat(properties.getStatsCsvPath()).isEqualTo("runtime/ingest-stats.csv");
    }
}
