package com.example.logproducer;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.LockSupport;

public final class Main {
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(5);

    private Main() {
    }

    public static void main(String[] args) throws Exception {
        try {
            if (Config.isHelp(args)) {
                System.out.print(Config.usage());
                return;
            }

            if (args.length > 0) {
                throw new IllegalArgumentException("producer does not accept CLI arguments");
            }

            Config config = Config.load();
            run(config);
        } catch (IllegalArgumentException | IOException exception) {
            System.err.println("invalid config: " + exception.getMessage());
            System.err.println();
            System.err.print(Config.usage());
            System.exit(1);
        }
    }

    private static void run(Config config) throws InterruptedException {
        HttpClient client = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .version(HttpClient.Version.HTTP_1_1)
            .build();
        Metrics metrics = new Metrics();
        try (ResponseFileLogger responseLogger = createResponseLogger(config)) {
            try (StatsCsvWriter statsCsvWriter = createStatsCsvWriter(config)) {
                run(config, client, metrics, responseLogger, statsCsvWriter);
            }
        } catch (IOException exception) {
            throw new IllegalArgumentException("cannot open log file: " + exception.getMessage(), exception);
        }
    }

    private static void run(
        Config config,
        HttpClient client,
        Metrics metrics,
        ResponseFileLogger responseLogger,
        StatsCsvWriter statsCsvWriter
    ) throws InterruptedException {
        ScheduledExecutorService statsExecutor = Executors.newSingleThreadScheduledExecutor();
        long sampleSeconds = Metrics.TPS_SAMPLE_INTERVAL.toSeconds();
        statsExecutor.scheduleAtFixedRate(
            () -> {
                metrics.updateTps();
                logStats(metrics.snapshot(), "interval", statsCsvWriter);
            },
            sampleSeconds,
            sampleSeconds,
            TimeUnit.SECONDS
        );

        long startNanos = System.nanoTime();
        long deadlineNanos = startNanos + Duration.ofSeconds(config.durationSeconds()).toNanos();
        runLoop(
            client,
            config.targetUrl(),
            config.tps(),
            config.rampUpSeconds(),
            startNanos,
            deadlineNanos,
            metrics,
            responseLogger
        );
        statsExecutor.shutdownNow();
        metrics.updateTps();
        logStats(metrics.snapshot(), "final", statsCsvWriter);
        System.out.println("[PRODUCER] completed " + metrics.snapshot().toString().substring("[PRODUCER] ".length()));
    }

    private static ResponseFileLogger createResponseLogger(Config config) throws IOException {
        ResponseFileLogger responseLogger = new ResponseFileLogger(config.responseLogPath());
        System.out.println("[PRODUCER] response log file: " + config.responseLogPath());
        return responseLogger;
    }

    private static StatsCsvWriter createStatsCsvWriter(Config config) throws IOException {
        if (config.statsCsvPath() == null) {
            return null;
        }
        StatsCsvWriter statsCsvWriter = new StatsCsvWriter(config.statsCsvPath());
        System.out.println("[PRODUCER] stats csv file: " + config.statsCsvPath());
        return statsCsvWriter;
    }

    private static void logStats(Metrics.Snapshot snapshot, String sampleType, StatsCsvWriter statsCsvWriter) {
        System.out.println(snapshot);
        if (statsCsvWriter != null) {
            statsCsvWriter.writeSnapshot(Instant.now(), sampleType, snapshot);
        }
    }

    private static void runLoop(
        HttpClient client,
        String targetUrl,
        int targetTps,
        int rampUpSeconds,
        long startNanos,
        long deadlineNanos,
        Metrics metrics,
        ResponseFileLogger responseLogger
    ) {
        PayloadGenerator generator = new PayloadGenerator(System.nanoTime());
        long sent = 0L;
        int maxInFlight = Math.max(16, targetTps);
        AtomicInteger inFlight = new AtomicInteger();

        while (true) {
            long now = System.nanoTime();
            if (now >= deadlineNanos) {
                waitForPending(inFlight);
                return;
            }

            long elapsedNanos = now - startNanos;
            long expectedSent = calculateExpectedSent(targetTps, elapsedNanos, rampUpSeconds);
            if (sent >= expectedSent || inFlight.get() >= maxInFlight) {
                long sleepNanos = Math.min(200_000L, deadlineNanos - now);
                if (sleepNanos > 0L) {
                    LockSupport.parkNanos(sleepNanos);
                }
                continue;
            }

            sendOnce(client, targetUrl, generator.next(), metrics, responseLogger, inFlight);
            sent++;
        }
    }

    private static void sendOnce(
        HttpClient client,
        String targetUrl,
        LogPayload payload,
        Metrics metrics,
        ResponseFileLogger responseLogger,
        AtomicInteger inFlight
    ) {
        long startedAt = System.nanoTime();
        HttpRequest request = HttpRequest.newBuilder()
            .uri(URI.create(targetUrl))
            .timeout(REQUEST_TIMEOUT)
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(payload.toJson()))
            .build();

        inFlight.incrementAndGet();
        CompletableFuture<HttpResponse<Void>> future = client.sendAsync(request, HttpResponse.BodyHandlers.discarding());
        future.whenComplete((response, exception) -> {
            long latencyNanos = System.nanoTime() - startedAt;
            try {
                if (exception != null) {
                    metrics.recordFailure(latencyNanos);
                    responseLogger.logFailure(payload, null, latencyNanos, exception);
                    return;
                }

                if (response.statusCode() == 202) {
                    metrics.recordSuccess(latencyNanos);
                    responseLogger.logSuccess(payload, response.statusCode(), latencyNanos);
                    return;
                }
                metrics.recordFailure(latencyNanos);
                responseLogger.logFailure(payload, response.statusCode(), latencyNanos, null);
            } finally {
                inFlight.decrementAndGet();
            }
        });
    }

    private static long calculateExpectedSent(int targetTps, long elapsedNanos, int rampUpSeconds) {
        if (rampUpSeconds <= 0) {
            return (elapsedNanos * targetTps) / 1_000_000_000L;
        }

        double elapsedSeconds = elapsedNanos / 1_000_000_000.0;
        double rampSeconds = rampUpSeconds;
        double expectedSent;
        if (elapsedSeconds < rampSeconds) {
            expectedSent = targetTps * elapsedSeconds * elapsedSeconds / (2.0 * rampSeconds);
        } else {
            expectedSent = targetTps * (elapsedSeconds - (rampSeconds / 2.0));
        }
        return (long) Math.floor(expectedSent);
    }

    private static void waitForPending(AtomicInteger inFlight) {
        while (inFlight.get() > 0) {
            LockSupport.parkNanos(500_000L);
        }
    }
}
