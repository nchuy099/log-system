package com.example.logingest.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.logingest.config.IngestProperties;
import com.example.logingest.metrics.LogMetrics;
import com.example.logingest.queue.LogQueue;
import com.example.logingest.repository.LogRepository;
import java.lang.reflect.Method;
import java.util.concurrent.ArrayBlockingQueue;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

class WorkerManagerTest {

    @Test
    void shouldStartConfiguredWorkerCount() throws Exception {
        IngestProperties properties = new IngestProperties();
        properties.setWorkerCount(3);
        LogMetrics metrics = new LogMetrics();
        WorkerManager manager = new WorkerManager(
            properties,
            new LogQueue(new ArrayBlockingQueue<>(10)),
            Mockito.mock(LogRepository.class),
            metrics,
            Mockito.mock(DeadLetterService.class)
        );

        Method startWorkers = WorkerManager.class.getDeclaredMethod("startWorkers");
        startWorkers.setAccessible(true);
        startWorkers.invoke(manager);

        assertThat(metrics.snapshot().runningWorkers()).isEqualTo(3);
        assertThat(metrics.snapshot().dispatchQueueSize()).isZero();

        manager.shutdown();
        assertThat(metrics.snapshot().runningWorkers()).isZero();
    }
}
