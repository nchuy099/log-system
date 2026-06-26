package com.example.logingest.controller;

import com.example.logingest.model.LogRequest;
import com.example.logingest.service.LogEventMapper;
import com.example.logingest.service.LogIngestionService;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping
public class LogController {

    private static final Logger log = LoggerFactory.getLogger(LogController.class);
    private static final long SLOW_INGEST_THRESHOLD_MS = 50L;

    private final LogEventMapper logEventMapper;
    private final LogIngestionService ingestionService;

    public LogController(LogEventMapper logEventMapper, LogIngestionService ingestionService) {
        this.logEventMapper = logEventMapper;
        this.ingestionService = ingestionService;
    }

    @PostMapping("/logs")
    public ResponseEntity<Void> ingest(@Valid @RequestBody LogRequest request) {
        long startedAt = System.nanoTime();
        boolean accepted = ingestionService.enqueue(logEventMapper.toLogEvent(request));
        long durationMs = (System.nanoTime() - startedAt) / 1_000_000L;
        if (durationMs > SLOW_INGEST_THRESHOLD_MS) {
            log.warn("Slow ingest controller: {} ms, queueSize={}", durationMs, ingestionService.queueSize());
        }
        return ResponseEntity.status(accepted ? HttpStatus.ACCEPTED : HttpStatus.TOO_MANY_REQUESTS).build();
    }

    @GetMapping("/stats")
    public StatsResponse stats() {
        return StatsResponse.from(ingestionService.stats());
    }
}
