package com.example.logingest.controller;

import com.example.logingest.metrics.OperationalStatsSnapshot;

public record StatsResponse(
    long received,
    long inserted,
    long rejected,
    long dropped,
    long queueSize,
    long receiveTps,
    long insertTps,
    long avgBatchSize
) {

    public static StatsResponse from(OperationalStatsSnapshot snapshot) {
        return new StatsResponse(
            snapshot.receivedTotal(),
            snapshot.insertedTotal(),
            snapshot.rejectedTotal(),
            snapshot.droppedTotal(),
            snapshot.queueSize(),
            snapshot.currentReceiveTps(),
            snapshot.currentInsertTps(),
            Math.round(snapshot.avgBatchSize())
        );
    }
}
