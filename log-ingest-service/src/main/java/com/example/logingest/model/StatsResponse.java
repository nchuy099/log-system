package com.example.logingest.model;

import java.time.LocalDateTime;

public record StatsResponse(
    LocalDateTime bucketTime,
    long totalLogs,
    long count2xx,
    long count3xx,
    long count4xx,
    long count5xx
) {
}
