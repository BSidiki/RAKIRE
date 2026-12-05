package com.rakire.service;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * La table view_events est partitionnée et sans clé primaire : elle n'est pas mappée en JPA.
 * Les visionnages sont accumulés côté application puis insérés par lots.
 */
@Component
public class ViewEventRecorder {

    public record ViewEvent(UUID videoId, UUID userId, int watchMs, boolean completed,
                            boolean offline, Instant createdAt) {}

    private final JdbcTemplate jdbc;

    public ViewEventRecorder(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void recordBatch(List<ViewEvent> events) {
        jdbc.batchUpdate("""
                INSERT INTO view_events (video_id, user_id, watch_ms, completed, offline, created_at)
                VALUES (?, ?, ?, ?, ?, ?)
                """, events, 500, (ps, e) -> {
            ps.setObject(1, e.videoId());
            ps.setObject(2, e.userId());
            ps.setInt(3, e.watchMs());
            ps.setBoolean(4, e.completed());
            ps.setBoolean(5, e.offline());
            ps.setTimestamp(6, Timestamp.from(e.createdAt()));
        });
    }
}
