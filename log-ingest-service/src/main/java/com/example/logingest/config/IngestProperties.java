package com.example.logingest.config;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "ingest")
public class IngestProperties {

    @NotBlank
    private String deadLetterPath = "runtime/failed-logs.ndjson";

    @Min(1)
    private int queueCapacity = 100;

    @Min(1)
    private int workerCount = 4;

    @Min(1)
    private int batchSize = 1_000;

    @Min(1)
    private long flushIntervalMs = 1_000;

    @Min(0)
    private int retryMaxRetries = 3;

    @Min(1)
    private long retryBaseDelayMs = 1_000;

    @Min(1)
    private long shutdownDrainTimeoutSeconds = 30;

    @Min(60_000)
    private long statsAggregationFixedDelayMs = 300_000;

    @Min(1)
    private int statsAggregationBucketMinutes = 5;

    private boolean statsAggregationEnabled = true;

    public int getQueueCapacity() {
        return queueCapacity;
    }

    public String getDeadLetterPath() {
        return deadLetterPath;
    }

    public void setDeadLetterPath(String deadLetterPath) {
        this.deadLetterPath = deadLetterPath;
    }

    public void setQueueCapacity(int queueCapacity) {
        this.queueCapacity = queueCapacity;
    }

    public int getWorkerCount() {
        return workerCount;
    }

    public void setWorkerCount(int workerCount) {
        this.workerCount = workerCount;
    }

    public int getBatchSize() {
        return batchSize;
    }

    public void setBatchSize(int batchSize) {
        this.batchSize = batchSize;
    }

    public long getFlushIntervalMs() {
        return flushIntervalMs;
    }

    public void setFlushIntervalMs(long flushIntervalMs) {
        this.flushIntervalMs = flushIntervalMs;
    }

    public int getRetryMaxRetries() {
        return retryMaxRetries;
    }

    public void setRetryMaxRetries(int retryMaxRetries) {
        this.retryMaxRetries = retryMaxRetries;
    }

    public long getRetryBaseDelayMs() {
        return retryBaseDelayMs;
    }

    public void setRetryBaseDelayMs(long retryBaseDelayMs) {
        this.retryBaseDelayMs = retryBaseDelayMs;
    }

    public long getShutdownDrainTimeoutSeconds() {
        return shutdownDrainTimeoutSeconds;
    }

    public void setShutdownDrainTimeoutSeconds(long shutdownDrainTimeoutSeconds) {
        this.shutdownDrainTimeoutSeconds = shutdownDrainTimeoutSeconds;
    }

    public long getStatsAggregationFixedDelayMs() {
        return statsAggregationFixedDelayMs;
    }

    public void setStatsAggregationFixedDelayMs(long statsAggregationFixedDelayMs) {
        this.statsAggregationFixedDelayMs = statsAggregationFixedDelayMs;
    }

    public int getStatsAggregationBucketMinutes() {
        return statsAggregationBucketMinutes;
    }

    public void setStatsAggregationBucketMinutes(int statsAggregationBucketMinutes) {
        this.statsAggregationBucketMinutes = statsAggregationBucketMinutes;
    }

    public boolean isStatsAggregationEnabled() {
        return statsAggregationEnabled;
    }

    public void setStatsAggregationEnabled(boolean statsAggregationEnabled) {
        this.statsAggregationEnabled = statsAggregationEnabled;
    }
}
