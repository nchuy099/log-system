package com.example.logingest.config;

import com.example.logingest.model.LogEvent;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class QueueConfig {

    @Bean
    public BlockingQueue<LogEvent> ingestQueue(IngestProperties properties) {
        return new ArrayBlockingQueue<>(properties.getQueueCapacity());
    }
}
