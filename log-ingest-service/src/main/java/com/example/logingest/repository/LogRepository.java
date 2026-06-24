package com.example.logingest.repository;

import com.example.logingest.model.LogEvent;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.List;
import org.springframework.jdbc.core.BatchPreparedStatementSetter;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class LogRepository {

    private static final String INSERT_SQL = """
        INSERT INTO access_logs(log_timestamp, ip, method, path, status)
        VALUES (?, ?, ?, ?, ?)
        """;

    private final JdbcTemplate jdbcTemplate;

    public LogRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public void batchInsert(List<LogEvent> events) {
        jdbcTemplate.batchUpdate(INSERT_SQL, new BatchPreparedStatementSetter() {
            @Override
            public void setValues(PreparedStatement ps, int i) throws SQLException {
                LogEvent event = events.get(i);
                ps.setTimestamp(1, Timestamp.valueOf(event.timestamp()));
                ps.setString(2, event.ip());
                ps.setString(3, event.method().name());
                ps.setString(4, event.path());
                ps.setInt(5, event.status());
            }

            @Override
            public int getBatchSize() {
                return events.size();
            }
        });
    }
}
