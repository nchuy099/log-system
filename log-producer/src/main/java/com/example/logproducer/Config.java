package com.example.logproducer;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

final class Config {
    private final String targetUrl;
    private final String responseLogPath;
    private final String statsCsvPath;
    private final int tps;
    private final int durationSeconds;
    private final int rampUpSeconds;

    private Config(
        String targetUrl,
        String responseLogPath,
        String statsCsvPath,
        int tps,
        int durationSeconds,
        int rampUpSeconds
    ) {
        this.targetUrl = targetUrl;
        this.responseLogPath = responseLogPath;
        this.statsCsvPath = statsCsvPath;
        this.tps = tps;
        this.durationSeconds = durationSeconds;
        this.rampUpSeconds = rampUpSeconds;
    }

    static Config load() throws IOException {
        Map<String, String> values = loadApplicationYaml();

        String targetUrl = requireString(values, "producer.target-url");
        String responseLogPath = requireString(values, "producer.response-log-path");
        String statsCsvPath = optionalString(values, "producer.stats-csv-path");
        int tps = parsePositiveInt("producer.tps", requireString(values, "producer.tps"));
        int durationSeconds = parsePositiveInt(
            "producer.duration-seconds",
            requireString(values, "producer.duration-seconds")
        );
        int rampUpSeconds = parseNonNegativeInt(
            "producer.ramp-up-seconds",
            values.getOrDefault("producer.ramp-up-seconds", "0")
        );

        if (targetUrl.isBlank()) {
            throw new IllegalArgumentException("producer.target-url must not be empty");
        }
        if (responseLogPath.isBlank()) {
            throw new IllegalArgumentException("producer.response-log-path must not be empty");
        }

        return new Config(targetUrl, responseLogPath, statsCsvPath, tps, durationSeconds, rampUpSeconds);
    }

    static boolean isHelp(String[] args) {
        for (String arg : args) {
            if ("--help".equals(arg) || "-h".equals(arg)) {
                return true;
            }
        }
        return false;
    }

    static String usage() {
        return """
            Usage:
              java -cp build/classes com.example.logproducer.Main
              java -jar build/libs/log-producer.jar

            Config file:
              src/main/resources/application.yml
            """;
    }

    private static Map<String, String> loadApplicationYaml() throws IOException {
        InputStream stream = Config.class.getClassLoader().getResourceAsStream("application.yml");
        if (stream == null) {
            throw new IllegalArgumentException("missing application.yml on classpath");
        }

        try (BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            Map<String, String> values = new HashMap<>();
            Deque<String> path = new ArrayDeque<>();
            Deque<Integer> indents = new ArrayDeque<>();
            String line;

            while ((line = reader.readLine()) != null) {
                String trimmedRight = stripTrailingWhitespace(line);
                String content = trimmedRight.trim();
                if (content.isEmpty() || content.startsWith("#")) {
                    continue;
                }

                int indent = countLeadingSpaces(trimmedRight);
                while (!indents.isEmpty() && indent <= indents.peek()) {
                    indents.pop();
                    path.pop();
                }

                int separatorIndex = content.indexOf(':');
                if (separatorIndex < 0) {
                    throw new IllegalArgumentException("invalid application.yml line: " + content);
                }

                String key = content.substring(0, separatorIndex).trim();
                String rawValue = content.substring(separatorIndex + 1).trim();
                if (rawValue.isEmpty()) {
                    path.push(key);
                    indents.push(indent);
                    continue;
                }

                values.put(buildKey(path, key), stripQuotes(rawValue));
            }
            return values;
        }
    }

    private static String requireString(Map<String, String> values, String key) {
        String value = values.get(key);
        if (value == null) {
            throw new IllegalArgumentException("missing " + key + " in application.yml");
        }
        return value;
    }

    private static int parsePositiveInt(String field, String rawValue) {
        final int parsed;
        try {
            parsed = Integer.parseInt(rawValue);
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException(field + " must be an integer", exception);
        }
        if (parsed <= 0) {
            throw new IllegalArgumentException(field + " must be greater than 0");
        }
        return parsed;
    }

    private static String optionalString(Map<String, String> values, String key) {
        String value = values.get(key);
        if (value == null || value.isBlank()) {
            return null;
        }
        return value;
    }

    private static int parseNonNegativeInt(String field, String rawValue) {
        final int parsed;
        try {
            parsed = Integer.parseInt(rawValue);
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException(field + " must be an integer", exception);
        }
        if (parsed < 0) {
            throw new IllegalArgumentException(field + " must be greater than or equal to 0");
        }
        return parsed;
    }

    private static int countLeadingSpaces(String value) {
        int index = 0;
        while (index < value.length() && value.charAt(index) == ' ') {
            index++;
        }
        return index;
    }

    private static String buildKey(Deque<String> path, String key) {
        if (path.isEmpty()) {
            return key;
        }

        StringBuilder builder = new StringBuilder();
        Iterator<String> iterator = path.descendingIterator();
        while (iterator.hasNext()) {
            builder.append(iterator.next()).append('.');
        }
        builder.append(key);
        return builder.toString();
    }

    private static String stripQuotes(String value) {
        if (value.length() >= 2) {
            boolean doubleQuoted = value.startsWith("\"") && value.endsWith("\"");
            boolean singleQuoted = value.startsWith("'") && value.endsWith("'");
            if (doubleQuoted || singleQuoted) {
                return value.substring(1, value.length() - 1);
            }
        }
        return value;
    }

    private static String stripTrailingWhitespace(String value) {
        int end = value.length();
        while (end > 0 && Character.isWhitespace(value.charAt(end - 1))) {
            end--;
        }
        return value.substring(0, end);
    }

    String targetUrl() {
        return targetUrl;
    }

    String responseLogPath() {
        return responseLogPath;
    }

    String statsCsvPath() {
        return statsCsvPath;
    }

    int tps() {
        return tps;
    }

    int durationSeconds() {
        return durationSeconds;
    }

    int rampUpSeconds() {
        return rampUpSeconds;
    }
}
