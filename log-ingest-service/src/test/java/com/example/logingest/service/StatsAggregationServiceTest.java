package com.example.logingest.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.logingest.config.IngestProperties;
import com.example.logingest.model.AggregatedBucketRow;
import com.example.logingest.model.StatsResponse;
import com.example.logingest.repository.AggregatedStatsRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

class StatsAggregationServiceTest {

    @Test
    void shouldAggregateMissingCompletedBuckets() {
        AggregatedStatsRepository repository = Mockito.mock(AggregatedStatsRepository.class);
        IngestProperties properties = properties();
        Clock clock = Clock.fixed(Instant.parse("2026-06-24T10:12:00Z"), ZoneId.of("UTC"));
        StatsAggregationService service = new StatsAggregationService(repository, properties, clock);

        when(repository.findLatestBucketStart()).thenReturn(Optional.of(LocalDateTime.parse("2026-06-24T10:00:00")));

        service.aggregateCompletedBuckets();

        verify(repository).upsertBucket(
            LocalDateTime.parse("2026-06-24T10:05:00"),
            LocalDateTime.parse("2026-06-24T10:10:00")
        );
    }

    @Test
    void shouldBackfillFromEarliestLogTimestamp() {
        AggregatedStatsRepository repository = Mockito.mock(AggregatedStatsRepository.class);
        IngestProperties properties = properties();
        Clock clock = Clock.fixed(Instant.parse("2026-06-24T10:12:00Z"), ZoneId.of("UTC"));
        StatsAggregationService service = new StatsAggregationService(repository, properties, clock);

        when(repository.findLatestBucketStart()).thenReturn(Optional.empty());
        when(repository.findEarliestLogTimestamp()).thenReturn(Optional.of(LocalDateTime.parse("2026-06-24T10:02:30")));

        service.aggregateCompletedBuckets();

        verify(repository).upsertBucket(
            LocalDateTime.parse("2026-06-24T10:00:00"),
            LocalDateTime.parse("2026-06-24T10:05:00")
        );
        verify(repository).upsertBucket(
            LocalDateTime.parse("2026-06-24T10:05:00"),
            LocalDateTime.parse("2026-06-24T10:10:00")
        );
    }

    @Test
    void shouldSkipOpenBucket() {
        AggregatedStatsRepository repository = Mockito.mock(AggregatedStatsRepository.class);
        IngestProperties properties = properties();
        Clock clock = Clock.fixed(Instant.parse("2026-06-24T10:04:00Z"), ZoneId.of("UTC"));
        StatsAggregationService service = new StatsAggregationService(repository, properties, clock);

        when(repository.findLatestBucketStart()).thenReturn(Optional.empty());
        when(repository.findEarliestLogTimestamp()).thenReturn(Optional.of(LocalDateTime.parse("2026-06-24T10:02:30")));

        service.aggregateCompletedBuckets();

        verify(repository, never()).upsertBucket(Mockito.any(), Mockito.any());
    }

    @Test
    void shouldReturnLatestAggregatedStats() {
        AggregatedStatsRepository repository = Mockito.mock(AggregatedStatsRepository.class);
        IngestProperties properties = properties();
        StatsAggregationService service = new StatsAggregationService(repository, properties, Clock.systemUTC());

        when(repository.findLatestBucketRow()).thenReturn(Optional.of(
            new AggregatedBucketRow(
                LocalDateTime.parse("2026-06-24T10:00:00"),
                120L,
                100L,
                0L,
                20L,
                0L
            )
        ));

        StatsResponse response = service.latestStats();

        assertThat(response.bucketTime()).isEqualTo(LocalDateTime.parse("2026-06-24T10:00:00"));
        assertThat(response.totalLogs()).isEqualTo(120L);
        assertThat(response.count2xx()).isEqualTo(100L);
        assertThat(response.count3xx()).isZero();
        assertThat(response.count4xx()).isEqualTo(20L);
        assertThat(response.count5xx()).isZero();
    }

    @Test
    void shouldReturnEmptyStatsWhenNoAggregateExists() {
        AggregatedStatsRepository repository = Mockito.mock(AggregatedStatsRepository.class);
        IngestProperties properties = properties();
        StatsAggregationService service = new StatsAggregationService(repository, properties, Clock.systemUTC());

        when(repository.findLatestBucketRow()).thenReturn(Optional.empty());

        StatsResponse response = service.latestStats();

        assertThat(response.bucketTime()).isNull();
        assertThat(response.totalLogs()).isZero();
        assertThat(response.count2xx()).isZero();
        assertThat(response.count3xx()).isZero();
        assertThat(response.count4xx()).isZero();
        assertThat(response.count5xx()).isZero();
    }

    private IngestProperties properties() {
        IngestProperties properties = new IngestProperties();
        properties.setStatsAggregationBucketMinutes(5);
        properties.setStatsAggregationFixedDelayMs(300_000);
        properties.setStatsAggregationEnabled(true);
        return properties;
    }
}
