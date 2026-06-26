package com.example.logingest.metrics;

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
        writer.write("timestamp,sampleType,received,inserted,rejected,dropped,queueSize,receiveTps,insertTps,avgBatchSize");
        writer.newLine();
        writer.flush();
    }

    synchronized void writeSnapshot(Instant timestamp, String sampleType, OperationalStatsSnapshot snapshot) {
        try {
            writer.write(timestamp.toString());
            writer.write(",");
            writer.write(sampleType);
            writer.write(",");
            writer.write(Long.toString(snapshot.receivedTotal()));
            writer.write(",");
            writer.write(Long.toString(snapshot.insertedTotal()));
            writer.write(",");
            writer.write(Long.toString(snapshot.rejectedTotal()));
            writer.write(",");
            writer.write(Long.toString(snapshot.droppedTotal()));
            writer.write(",");
            writer.write(Long.toString(snapshot.queueSize()));
            writer.write(",");
            writer.write(Long.toString(snapshot.currentReceiveTps()));
            writer.write(",");
            writer.write(Long.toString(snapshot.currentInsertTps()));
            writer.write(",");
            writer.write(formatDecimal(snapshot.avgBatchSize()));
            writer.newLine();
            writer.flush();
        } catch (IOException exception) {
            throw new IllegalStateException("failed to write ingestion stats csv", exception);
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
