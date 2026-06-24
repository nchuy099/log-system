package com.example.logingest.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.logingest.model.HttpMethod;
import com.example.logingest.model.LogEvent;
import com.example.logingest.model.LogRequest;
import org.junit.jupiter.api.Test;

class LogEventMapperTest {

    private final LogEventMapper mapper = new LogEventMapper();

    @Test
    void shouldMapValidRequest() {
        LogRequest request = new LogRequest();
        request.setTimestamp("2026-06-23T10:15:30");
        request.setIp("192.168.1.10");
        request.setMethod("GET");
        request.setPath("/api/products");
        request.setStatus(200);

        LogEvent event = mapper.toLogEvent(request);

        assertThat(event.method()).isEqualTo(HttpMethod.GET);
        assertThat(event.path()).isEqualTo("/api/products");
    }

    @Test
    void shouldRejectInvalidMethod() {
        LogRequest request = new LogRequest();
        request.setTimestamp("2026-06-23T10:15:30");
        request.setIp("192.168.1.10");
        request.setMethod("PATCH");
        request.setPath("/api/products");
        request.setStatus(200);

        assertThatThrownBy(() -> mapper.toLogEvent(request))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("method");
    }
}
