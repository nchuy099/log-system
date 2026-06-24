package com.example.logproducer;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Random;

final class PayloadGenerator {
    private static final DateTimeFormatter TIMESTAMP_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");

    private final Random random;
    private final String[] paths = {
        "/api/products",
        "/api/orders",
        "/api/users",
        "/api/cart",
        "/api/payment",
        "/api/search"
    };
    private final String[] methods = {"GET", "POST", "PUT", "DELETE"};
    private final int[] statuses = {200, 201, 400, 401, 404, 500};

    PayloadGenerator(long seed) {
        this.random = new Random(seed);
    }

    LogPayload next() {
        return new LogPayload(
            LocalDateTime.now().format(TIMESTAMP_FORMATTER),
            random.nextInt(256) + "." + random.nextInt(256) + "." + random.nextInt(256) + "." + random.nextInt(256),
            methods[random.nextInt(methods.length)],
            paths[random.nextInt(paths.length)],
            statuses[random.nextInt(statuses.length)]
        );
    }
}
