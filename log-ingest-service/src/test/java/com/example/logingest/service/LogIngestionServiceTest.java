package com.example.logingest.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import com.example.logingest.config.IngestProperties;
import com.example.logingest.metrics.LogMetrics;
import com.example.logingest.model.HttpMethod;
import com.example.logingest.model.LogEvent;
import com.example.logingest.model.StatsResponse;
import com.example.logingest.queue.LogQueue;
import java.time.LocalDateTime;
import java.util.concurrent.ArrayBlockingQueue;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

class LogIngestionServiceTest {

    @Test
    void shouldRejectWhenQueueIsFull() {
        IngestProperties properties = new IngestProperties();
        properties.setQueueCapacity(1);
        LogQueue queue = new LogQueue(new ArrayBlockingQueue<>(1));
        LogMetrics metrics = new LogMetrics();
        StatsAggregationService statsAggregationService = Mockito.mock(StatsAggregationService.class);
        LogIngestionService service = new LogIngestionService(queue, metrics, properties, statsAggregationService);

        assertThat(service.enqueue(event())).isTrue();
        assertThat(service.enqueue(event())).isFalse();
        assertThat(metrics.snapshot().rejectedTotal()).isEqualTo(1);
    }

    @Test
    void shouldReturnAggregatedStats() {
        IngestProperties properties = new IngestProperties();
        LogQueue queue = new LogQueue(new ArrayBlockingQueue<>(1));
        LogMetrics metrics = new LogMetrics();
        StatsAggregationService statsAggregationService = Mockito.mock(StatsAggregationService.class);
        StatsResponse expected = new StatsResponse(null, 0L, 0L, 0L, 0L, 0L);
        when(statsAggregationService.latestStats()).thenReturn(expected);

        LogIngestionService service = new LogIngestionService(queue, metrics, properties, statsAggregationService);

        assertThat(service.currentStats()).isEqualTo(expected);
    }

    private LogEvent event() {
        return new LogEvent(LocalDateTime.parse("2026-06-23T10:15:30"), "192.168.1.1", HttpMethod.GET, "/api", 200);
    }
}
