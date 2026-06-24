package com.example.logingest.service;

import com.example.logingest.model.HttpMethod;
import com.example.logingest.model.LogEvent;
import com.example.logingest.model.LogRequest;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import org.springframework.stereotype.Component;

@Component
public class LogEventMapper {

    public LogEvent toLogEvent(LogRequest request) {
        LocalDateTime timestamp = parseTimestamp(request.getTimestamp());
        validateIp(request.getIp());
        HttpMethod method = parseMethod(request.getMethod());
        String path = parsePath(request.getPath());
        return new LogEvent(timestamp, request.getIp(), method, path, request.getStatus());
    }

    private LocalDateTime parseTimestamp(String rawTimestamp) {
        try {
            return LocalDateTime.parse(rawTimestamp);
        } catch (DateTimeParseException exception) {
            throw new IllegalArgumentException("timestamp must be ISO-8601 local date time");
        }
    }

    private void validateIp(String ip) {
        try {
            InetAddress.getByName(ip);
        } catch (UnknownHostException exception) {
            throw new IllegalArgumentException("ip must be a valid IPv4 or IPv6 address");
        }
    }

    private HttpMethod parseMethod(String rawMethod) {
        try {
            return HttpMethod.valueOf(rawMethod.toUpperCase());
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException("method must be one of GET, POST, PUT, DELETE");
        }
    }

    private String parsePath(String rawPath) {
        if (!rawPath.startsWith("/")) {
            throw new IllegalArgumentException("path must start with /");
        }
        if (rawPath.length() > 255) {
            throw new IllegalArgumentException("path must be at most 255 characters");
        }
        return rawPath;
    }
}
