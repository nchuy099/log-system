package com.example.logingest.worker;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;

import com.example.logingest.metrics.LogMetrics;
import com.example.logingest.model.HttpMethod;
import com.example.logingest.model.LogEvent;
import com.example.logingest.queue.LogQueue;
import com.example.logingest.repository.LogRepository;
import com.example.logingest.service.DeadLetterService;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.concurrent.ArrayBlockingQueue;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

class BatchLogWorkerTest {

    @Test
    void shouldWriteDeadLetterAfterRetries() throws Exception {
        LogQueue queue = new LogQueue(new ArrayBlockingQueue<>(10));
        queue.offer(event());
        LogRepository repository = Mockito.mock(LogRepository.class);
        doThrow(new RuntimeException("db down")).when(repository).batchInsert(anyList());
        LogMetrics metrics = new LogMetrics();
        DeadLetterService deadLetterService = Mockito.mock(DeadLetterService.class);

        BatchLogWorker worker = new BatchLogWorker(
            0,
            queue,
            repository,
            metrics,
            deadLetterService,
            10,
            Duration.ofMillis(10),
            1,
            Duration.ofMillis(1)
        );

        Thread thread = new Thread(worker);
        thread.start();
        Thread.sleep(50);
        worker.stop();
        thread.join(1_000);

        verify(deadLetterService).writeBatch(anyList(), Mockito.eq(2), Mockito.contains("db down"));
        assertThat(metrics.snapshot().droppedTotal()).isEqualTo(1);
    }

    private LogEvent event() {
        return new LogEvent(LocalDateTime.parse("2026-06-23T10:15:30"), "192.168.1.1", HttpMethod.GET, "/api", 200);
    }
}
