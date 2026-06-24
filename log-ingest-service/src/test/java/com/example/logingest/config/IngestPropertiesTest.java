package com.example.logingest.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;

class IngestPropertiesTest {

    @Test
    void shouldBindDeadLetterPath() {
        MapConfigurationPropertySource source = new MapConfigurationPropertySource();
        source.put("ingest.dead-letter-path", "runtime/instance1/failed-logs.ndjson");
        source.put("ingest.queue-capacity", "100");
        source.put("ingest.worker-count", "4");
        source.put("ingest.batch-size", "1000");
        source.put("ingest.flush-interval-ms", "1000");
        source.put("ingest.retry-max-retries", "3");
        source.put("ingest.retry-base-delay-ms", "1000");
        source.put("ingest.shutdown-drain-timeout-seconds", "30");
        source.put("ingest.stats-aggregation-enabled", "true");
        source.put("ingest.stats-aggregation-fixed-delay-ms", "300000");
        source.put("ingest.stats-aggregation-bucket-minutes", "5");

        IngestProperties properties = new Binder(source)
            .bind("ingest", IngestProperties.class)
            .orElseThrow(() -> new AssertionError("expected ingest properties to bind"));

        assertThat(properties.getDeadLetterPath()).isEqualTo("runtime/instance1/failed-logs.ndjson");
        assertThat(properties.getStatsAggregationFixedDelayMs()).isEqualTo(300_000);
        assertThat(properties.getStatsAggregationBucketMinutes()).isEqualTo(5);
        assertThat(properties.isStatsAggregationEnabled()).isTrue();
    }
}
