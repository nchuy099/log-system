package com.example.logproducer;

import java.io.BufferedWriter;
import java.io.Closeable;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.util.Locale;

final class StatsCsvWriter implements Closeable {
    private final BufferedWriter writer;

    StatsCsvWriter(String outputPath) throws IOException {
        Path path = Path.of(outputPath);
        Path parent = path.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        writer = Files.newBufferedWriter(
            path,
            StandardCharsets.UTF_8,
            StandardOpenOption.CREATE,
            StandardOpenOption.TRUNCATE_EXISTING,
            StandardOpenOption.WRITE
        );
        writer.write(
            "timestamp,sampleType,sentTotal,sentSuccess,sentFailed,currentTps,averageLatencyMs,p50LatencyMs,p95LatencyMs,p99LatencyMs"
        );
        writer.newLine();
        writer.flush();
    }

    synchronized void writeSnapshot(Instant timestamp, String sampleType, Metrics.Snapshot snapshot) {
        try {
            writer.write(timestamp.toString());
            writer.write(",");
            writer.write(sampleType);
            writer.write(",");
            writer.write(Long.toString(snapshot.sentTotal()));
            writer.write(",");
            writer.write(Long.toString(snapshot.sentSuccess()));
            writer.write(",");
            writer.write(Long.toString(snapshot.sentFailed()));
            writer.write(",");
            writer.write(Long.toString(snapshot.currentTps()));
            writer.write(",");
            writer.write(formatDecimal(snapshot.averageLatencyMs()));
            writer.write(",");
            writer.write(formatDecimal(snapshot.p50LatencyMs()));
            writer.write(",");
            writer.write(formatDecimal(snapshot.p95LatencyMs()));
            writer.write(",");
            writer.write(formatDecimal(snapshot.p99LatencyMs()));
            writer.newLine();
            writer.flush();
        } catch (IOException exception) {
            throw new IllegalStateException("failed to write producer stats csv", exception);
        }
    }

    private String formatDecimal(double value) {
        return String.format(Locale.US, "%.3f", value);
    }

    @Override
    public synchronized void close() throws IOException {
        writer.close();
    }
}
