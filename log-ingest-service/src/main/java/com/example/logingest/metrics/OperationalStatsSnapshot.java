package com.example.logingest.metrics;

public record OperationalStatsSnapshot(
    long receivedTotal,
    long insertedTotal,
    long rejectedTotal,
    long droppedTotal,
    long dbErrorTotal,
    long queueSize,
    long dispatchQueueSize,
    long queueCapacity,
    long currentReceiveTps,
    long currentInsertTps,
    double avgBatchSize,
    long runningWorkers
) {
}
