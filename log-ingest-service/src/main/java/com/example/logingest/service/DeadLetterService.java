package com.example.logingest.service;

import com.example.logingest.config.IngestProperties;
import com.example.logingest.model.LogEvent;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class DeadLetterService {

    private static final Logger log = LoggerFactory.getLogger(DeadLetterService.class);

    private final ObjectMapper objectMapper;
    private final Path deadLetterPath;

    public DeadLetterService(ObjectMapper objectMapper, IngestProperties properties) {
        this.objectMapper = objectMapper;
        this.deadLetterPath = Path.of(properties.getDeadLetterPath());
    }

    public synchronized void writeBatch(List<LogEvent> batch, int attemptCount, String errorMessage) {
        try {
            Files.createDirectories(deadLetterPath.getParent());
            StringBuilder payload = new StringBuilder();
            for (LogEvent event : batch) {
                Map<String, Object> entry = new LinkedHashMap<>();
                entry.put("failedAt", Instant.now().toString());
                entry.put("attemptCount", attemptCount);
                entry.put("errorMessage", errorMessage);
                entry.put("event", event);
                payload.append(objectMapper.writeValueAsString(entry)).append('\n');
            }
            Files.writeString(
                deadLetterPath,
                payload.toString(),
                StandardCharsets.UTF_8,
                StandardOpenOption.CREATE,
                StandardOpenOption.WRITE,
                StandardOpenOption.APPEND
            );
        } catch (IOException ioException) {
            log.error("Failed to write dead-letter batch", ioException);
        }
    }
}
