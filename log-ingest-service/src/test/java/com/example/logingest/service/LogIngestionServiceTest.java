package com.example.logingest.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.logingest.config.IngestProperties;
import com.example.logingest.metrics.LogMetrics;
import com.example.logingest.model.HttpMethod;
import com.example.logingest.model.LogEvent;
import com.example.logingest.queue.LogQueue;
import java.time.LocalDateTime;
import java.util.concurrent.ArrayBlockingQueue;
import org.junit.jupiter.api.Test;

class LogIngestionServiceTest {

    @Test
    void shouldRejectWhenQueueIsFull() {
        IngestProperties properties = new IngestProperties();
        properties.setQueueCapacity(1);
        LogQueue queue = new LogQueue(new ArrayBlockingQueue<>(1));
        LogMetrics metrics = new LogMetrics();
        LogIngestionService service = new LogIngestionService(queue, metrics, properties);

        assertThat(service.enqueue(event())).isTrue();
        assertThat(service.enqueue(event())).isFalse();
        assertThat(metrics.snapshot().rejectedTotal()).isEqualTo(1);
    }

    private LogEvent event() {
        return new LogEvent(LocalDateTime.parse("2026-06-23T10:15:30"), "192.168.1.1", HttpMethod.GET, "/api", 200);
    }
}
