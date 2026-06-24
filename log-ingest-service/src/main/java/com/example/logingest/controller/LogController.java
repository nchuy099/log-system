package com.example.logingest.controller;

import com.example.logingest.model.LogRequest;
import com.example.logingest.model.StatsResponse;
import com.example.logingest.service.LogEventMapper;
import com.example.logingest.service.LogIngestionService;
import jakarta.validation.Valid;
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

    private final LogEventMapper logEventMapper;
    private final LogIngestionService ingestionService;

    public LogController(LogEventMapper logEventMapper, LogIngestionService ingestionService) {
        this.logEventMapper = logEventMapper;
        this.ingestionService = ingestionService;
    }

    @PostMapping("/logs")
    public ResponseEntity<Void> ingest(@Valid @RequestBody LogRequest request) {
        boolean accepted = ingestionService.enqueue(logEventMapper.toLogEvent(request));
        return ResponseEntity.status(accepted ? HttpStatus.ACCEPTED : HttpStatus.TOO_MANY_REQUESTS).build();
    }

    @GetMapping("/stats")
    public StatsResponse stats() {
        return ingestionService.currentStats();
    }
}
