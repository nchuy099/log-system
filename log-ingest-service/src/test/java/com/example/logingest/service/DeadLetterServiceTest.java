package com.example.logingest.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.logingest.config.IngestProperties;
import com.example.logingest.model.HttpMethod;
import com.example.logingest.model.LogEvent;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DeadLetterServiceTest {

    @TempDir
    Path tempDir;

    @Test
    void shouldWriteBatchToConfiguredPath() throws Exception {
        IngestProperties properties = new IngestProperties();
        Path deadLetterPath = tempDir.resolve("instance1").resolve("failed-logs.ndjson");
        properties.setDeadLetterPath(deadLetterPath.toString());
        ObjectMapper objectMapper = JsonMapper.builder().findAndAddModules().build();
        DeadLetterService deadLetterService = new DeadLetterService(objectMapper, properties);

        deadLetterService.writeBatch(List.of(event()), 2, "db down");

        assertThat(Files.exists(deadLetterPath)).isTrue();
        assertThat(Files.readString(deadLetterPath))
            .contains("\"attemptCount\":2")
            .contains("\"errorMessage\":\"db down\"")
            .contains("\"path\":\"/api\"");
    }

    private LogEvent event() {
        return new LogEvent(LocalDateTime.parse("2026-06-23T10:15:30"), "192.168.1.1", HttpMethod.GET, "/api", 200);
    }
}
