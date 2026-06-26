package com.example.logingest.worker;

import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.timeout;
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
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

class BatchDispatchConsumerTest {

    @Test
    void shouldDispatchBatchToExecutionPool() throws Exception {
        LogQueue queue = new LogQueue(new ArrayBlockingQueue<>(10));
        queue.offer(event());
        LogRepository repository = Mockito.mock(LogRepository.class);
        LogMetrics metrics = new LogMetrics();
        DeadLetterService deadLetterService = Mockito.mock(DeadLetterService.class);
        ThreadPoolExecutor executionExecutor = new ThreadPoolExecutor(
            1,
            1,
            0L,
            TimeUnit.MILLISECONDS,
            new ArrayBlockingQueue<>(2)
        );
        executionExecutor.prestartAllCoreThreads();

        BatchDispatchConsumer consumer = new BatchDispatchConsumer(
            queue,
            executionExecutor,
            repository,
            metrics,
            deadLetterService,
            10,
            Duration.ofMillis(10),
            1,
            Duration.ofMillis(1)
        );

        Thread thread = new Thread(consumer);
        thread.start();

        verify(repository, timeout(500)).batchInsert(anyList());

        consumer.stop();
        thread.join(1_000);
        executionExecutor.shutdownNow();
    }

    private LogEvent event() {
        return new LogEvent(LocalDateTime.parse("2026-06-23T10:15:30"), "192.168.1.1", HttpMethod.GET, "/api", 200);
    }
}
