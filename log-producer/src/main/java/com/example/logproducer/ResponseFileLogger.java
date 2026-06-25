package com.example.logproducer;

import java.io.BufferedWriter;
import java.io.Closeable;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;

final class ResponseFileLogger implements Closeable {
    private final BufferedWriter writer;

    ResponseFileLogger(String outputPath) throws IOException {
        Path path = Path.of(outputPath);
        Path parent = path.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        this.writer = Files.newBufferedWriter(
            path,
            StandardCharsets.UTF_8,
            StandardOpenOption.CREATE,
            StandardOpenOption.TRUNCATE_EXISTING,
            StandardOpenOption.WRITE
        );
    }

    synchronized void logSuccess(LogPayload payload, int statusCode, long latencyNanos) {
        writeLine(payload, statusCode, latencyNanos, "accepted", null);
    }

    synchronized void logFailure(LogPayload payload, Integer statusCode, long latencyNanos, Throwable exception) {
        writeLine(payload, statusCode, latencyNanos, "failed", exception == null ? null : exception.toString());
    }

    private void writeLine(
        LogPayload payload,
        Integer statusCode,
        long latencyNanos,
        String result,
        String error
    ) {
        try {
            writer.write("{\"loggedAt\":\"");
            writer.write(Instant.now().toString());
            writer.write("\",\"result\":\"");
            writer.write(result);
            writer.write("\",\"statusCode\":");
            writer.write(statusCode == null ? "null" : Integer.toString(statusCode));
            writer.write(",\"latencyMs\":");
            writer.write(String.format(java.util.Locale.US, "%.3f", latencyNanos / 1_000_000.0));
            writer.write(",\"timestamp\":\"");
            writer.write(escape(payload.timestamp()));
            writer.write("\",\"ip\":\"");
            writer.write(escape(payload.ip()));
            writer.write("\",\"method\":\"");
            writer.write(escape(payload.method()));
            writer.write("\",\"path\":\"");
            writer.write(escape(payload.path()));
            writer.write("\",\"status\":");
            writer.write(Integer.toString(payload.status()));
            writer.write(",\"error\":");
            if (error == null) {
                writer.write("null");
            } else {
                writer.write("\"");
                writer.write(escape(error));
                writer.write("\"");
            }
            writer.write("}");
            writer.newLine();
            writer.flush();
        } catch (IOException exception) {
            throw new IllegalStateException("failed to write producer response log", exception);
        }
    }

    private String escape(String value) {
        return value
            .replace("\\", "\\\\")
            .replace("\"", "\\\"");
    }

    @Override
    public synchronized void close() throws IOException {
        writer.close();
    }
}
