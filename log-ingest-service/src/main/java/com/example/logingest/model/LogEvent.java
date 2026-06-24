package com.example.logingest.model;

import java.time.LocalDateTime;

public record LogEvent(
    LocalDateTime timestamp,
    String ip,
    HttpMethod method,
    String path,
    int status
) {
}
