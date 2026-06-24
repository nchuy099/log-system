package com.example.logingest.service;

import com.example.logingest.config.IngestProperties;
import com.example.logingest.model.StatsResponse;
import com.example.logingest.repository.AggregatedStatsRepository;
import java.time.Clock;
import java.time.LocalDateTime;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

@Service
public class StatsAggregationService {

    private final AggregatedStatsRepository repository;
    private final IngestProperties properties;
    private final Clock clock;

    @Autowired
    public StatsAggregationService(AggregatedStatsRepository repository, IngestProperties properties) {
        this(repository, properties, Clock.systemDefaultZone());
    }

    StatsAggregationService(AggregatedStatsRepository repository, IngestProperties properties, Clock clock) {
        this.repository = repository;
        this.properties = properties;
        this.clock = clock;
    }

    @Scheduled(
        fixedDelayString = "${ingest.stats-aggregation-fixed-delay-ms:300000}",
        initialDelayString = "${ingest.stats-aggregation-fixed-delay-ms:300000}"
    )
    public void aggregateScheduled() {
        if (!properties.isStatsAggregationEnabled()) {
            return;
        }
        aggregateCompletedBuckets();
    }

    public void aggregateCompletedBuckets() {
        int bucketMinutes = properties.getStatsAggregationBucketMinutes();
        LocalDateTime latestCompletedBucketStart = latestCompletedBucketStart(bucketMinutes);
        if (latestCompletedBucketStart == null) {
            return;
        }

        LocalDateTime nextBucketStart = repository.findLatestBucketStart()
            .map(value -> value.plusMinutes(bucketMinutes))
            .orElseGet(() -> repository.findEarliestLogTimestamp()
                .map(value -> floorToBucket(value, bucketMinutes))
                .orElse(null));
        if (nextBucketStart == null || nextBucketStart.isAfter(latestCompletedBucketStart)) {
            return;
        }

        LocalDateTime bucketStart = nextBucketStart;
        while (!bucketStart.isAfter(latestCompletedBucketStart)) {
            repository.upsertBucket(bucketStart, bucketStart.plusMinutes(bucketMinutes));
            bucketStart = bucketStart.plusMinutes(bucketMinutes);
        }
    }

    public StatsResponse latestStats() {
        return repository.findLatestBucketRow()
            .map(row -> new StatsResponse(
                row.bucketTime(),
                row.totalLogs(),
                row.count2xx(),
                row.count3xx(),
                row.count4xx(),
                row.count5xx()
            ))
            .orElseGet(() -> new StatsResponse(null, 0L, 0L, 0L, 0L, 0L));
    }

    private LocalDateTime latestCompletedBucketStart(int bucketMinutes) {
        LocalDateTime currentBucketStart = floorToBucket(LocalDateTime.now(clock), bucketMinutes);
        LocalDateTime latestCompleted = currentBucketStart.minusMinutes(bucketMinutes);
        return latestCompleted.getYear() < 1 ? null : latestCompleted;
    }

    private LocalDateTime floorToBucket(LocalDateTime value, int bucketMinutes) {
        int flooredMinute = (value.getMinute() / bucketMinutes) * bucketMinutes;
        return value.withSecond(0).withNano(0).withMinute(flooredMinute);
    }
}
