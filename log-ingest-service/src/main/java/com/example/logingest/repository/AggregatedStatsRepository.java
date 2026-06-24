package com.example.logingest.repository;

import com.example.logingest.model.AggregatedBucketRow;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class AggregatedStatsRepository {

    private static final String UPSERT_BUCKET_SQL = """
        INSERT INTO access_log_stats_5m(bucket_time, total_logs, count_2xx, count_3xx, count_4xx, count_5xx)
        SELECT
            ?,
            COUNT(*) AS total_logs,
            COUNT(*) FILTER (WHERE status BETWEEN 200 AND 299) AS count_2xx,
            COUNT(*) FILTER (WHERE status BETWEEN 300 AND 399) AS count_3xx,
            COUNT(*) FILTER (WHERE status BETWEEN 400 AND 499) AS count_4xx,
            COUNT(*) FILTER (WHERE status BETWEEN 500 AND 599) AS count_5xx
        FROM access_logs
        WHERE log_timestamp >= ? AND log_timestamp < ?
        ON CONFLICT (bucket_time) DO UPDATE
        SET total_logs = EXCLUDED.total_logs,
            count_2xx = EXCLUDED.count_2xx,
            count_3xx = EXCLUDED.count_3xx,
            count_4xx = EXCLUDED.count_4xx,
            count_5xx = EXCLUDED.count_5xx,
            updated_at = CURRENT_TIMESTAMP
        """;

    private final JdbcTemplate jdbcTemplate;

    public AggregatedStatsRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public Optional<LocalDateTime> findEarliestLogTimestamp() {
        return Optional.ofNullable(jdbcTemplate.queryForObject(
            "SELECT MIN(log_timestamp) FROM access_logs",
            (resultSet, rowNum) -> toLocalDateTime(resultSet, 1)
        ));
    }

    public Optional<LocalDateTime> findLatestBucketStart() {
        return Optional.ofNullable(jdbcTemplate.queryForObject(
            "SELECT MAX(bucket_time) FROM access_log_stats_5m",
            (resultSet, rowNum) -> toLocalDateTime(resultSet, 1)
        ));
    }

    public void upsertBucket(LocalDateTime bucketStart, LocalDateTime bucketEnd) {
        Timestamp bucketStartTimestamp = Timestamp.valueOf(bucketStart);
        Timestamp bucketEndTimestamp = Timestamp.valueOf(bucketEnd);
        jdbcTemplate.update(
            UPSERT_BUCKET_SQL,
            bucketStartTimestamp,
            bucketStartTimestamp,
            bucketEndTimestamp
        );
    }

    public Optional<AggregatedBucketRow> findLatestBucketRow() {
        return jdbcTemplate.query(
            """
            SELECT bucket_time, total_logs, count_2xx, count_3xx, count_4xx, count_5xx
            FROM access_log_stats_5m
            WHERE bucket_time = (SELECT MAX(bucket_time) FROM access_log_stats_5m)
            """,
            this::mapRow
        ).stream().findFirst();
    }

    private AggregatedBucketRow mapRow(ResultSet resultSet, int rowNum) throws SQLException {
        return new AggregatedBucketRow(
            resultSet.getTimestamp("bucket_time").toLocalDateTime(),
            resultSet.getLong("total_logs"),
            resultSet.getLong("count_2xx"),
            resultSet.getLong("count_3xx"),
            resultSet.getLong("count_4xx"),
            resultSet.getLong("count_5xx")
        );
    }

    private LocalDateTime toLocalDateTime(ResultSet resultSet, int columnIndex) throws SQLException {
        Timestamp timestamp = resultSet.getTimestamp(columnIndex);
        return timestamp == null ? null : timestamp.toLocalDateTime();
    }
}
