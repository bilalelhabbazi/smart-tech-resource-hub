package ma.isga.sth.service;

import ma.isga.sth.domain.Enums;
import ma.isga.sth.domain.RecommendationClick;
import ma.isga.sth.domain.UserEvent;
import ma.isga.sth.dto.EventDtos.EventMessage;
import ma.isga.sth.repo.RecommendationClickRepository;
import ma.isga.sth.repo.RecommendationImpressionRepository;
import ma.isga.sth.repo.ResourceRepository;
import ma.isga.sth.repo.UserEventRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Validation + persistance idempotente d'un événement (appelé par le consommateur Kafka ou en direct). */
@Service
public class EventPersister {
    private final UserEventRepository events;
    private final ResourceRepository resources;
    private final RecommendationImpressionRepository impressions;
    private final RecommendationClickRepository clicks;
    private final JdbcTemplate jdbc;

    public EventPersister(UserEventRepository events, ResourceRepository resources,
                          RecommendationImpressionRepository impressions, RecommendationClickRepository clicks,
                          JdbcTemplate jdbc) {
        this.events = events;
        this.resources = resources;
        this.impressions = impressions;
        this.clicks = clicks;
        this.jdbc = jdbc;
    }

    @Transactional
    public boolean persist(EventMessage m) {
        if (m.eventId() == null || m.type() == null) return false;
        if (events.existsByEventId(m.eventId())) return false;            // rejeu : déjà traité
        if (m.resourceId() != null && !resources.existsById(m.resourceId())) return false;

        UserEvent e = new UserEvent();
        e.setEventId(m.eventId());
        e.setUserId(m.userId());
        e.setSessionId(m.sessionId());
        e.setResourceId(m.resourceId());
        e.setEventType(m.type());
        e.setSlot(m.slot());
        e.setRequestId(m.requestId());
        e.setModelName(m.modelName());
        e.setModelVersion(m.modelVersion());
        e.setPosition(m.position());
        e.setDwellMs(m.dwellMs() == null ? null : Math.max(0, Math.min(m.dwellMs(), 6 * 3600_000L)));
        e.setValue(m.value());
        e.setMetadata(isVideo(m.type()) ? videoMetadata(m) : m.metadata());
        e.setSynthetic(m.synthetic());
        if (m.occurredAt() != null) e.setCreatedAt(m.occurredAt());

        // Clic sur recommandation : on rattache la liste affichée (modèle, version) pour mesurer le CTR
        if (m.type() == Enums.EventType.RECO_CLICK && m.requestId() != null && m.resourceId() != null) {
            impressions.findByRequestId(m.requestId()).ifPresent(imp -> {
                e.setModelName(imp.getModelName());
                e.setModelVersion(imp.getModelVersion());
                e.setSlot(imp.getSlot());
                if (!clicks.existsByRequestIdAndResourceId(m.requestId(), m.resourceId())) {
                    RecommendationClick c = new RecommendationClick();
                    c.setRequestId(m.requestId());
                    c.setUserId(m.userId());
                    c.setResourceId(m.resourceId());
                    c.setPosition(m.position());
                    clicks.save(c);
                }
            });
        }
        try {
            events.save(e);
            if (isVideo(m.type()) && m.watchSessionId() != null && m.resourceId() != null) {
                upsertWatchSession(m);
            }
            return true;
        } catch (DataIntegrityViolationException dup) {
            return false;
        }
    }

    static boolean isVideo(Enums.EventType t) {
        return t.name().startsWith("VIDEO_");
    }

    private static String videoMetadata(EventMessage m) {
        StringBuilder b = new StringBuilder("{");
        if (m.watchSessionId() != null) b.append("\"watch\":\"").append(m.watchSessionId()).append("\",");
        if (m.videoPosition() != null) b.append("\"pos\":").append(round(m.videoPosition())).append(',');
        if (m.videoDuration() != null) b.append("\"dur\":").append(round(m.videoDuration())).append(',');
        if (m.videoPosition() != null && m.videoDuration() != null && m.videoDuration() > 0)
            b.append("\"pct\":").append(Math.min(100, Math.round(100 * m.videoPosition() / m.videoDuration()))).append(',');
        if (m.playbackRate() != null) b.append("\"rate\":").append(m.playbackRate()).append(',');
        if (m.seekFrom() != null) b.append("\"from\":").append(round(m.seekFrom())).append(',');
        if (b.length() > 1) b.setLength(b.length() - 1);
        return b.append('}').toString();
    }

    private static double round(double v) {
        return Math.round(v * 10) / 10.0;
    }

    /** Agrégat par séance de visionnage : temps réellement regardé, position max, pauses, déplacements, vitesse. */
    private void upsertWatchSession(EventMessage m) {
        double watched = m.type() == Enums.EventType.VIDEO_PROGRESS && m.value() != null
                ? Math.max(0, Math.min(m.value(), 600)) : 0;               // borne anti-abus : 10 min par heartbeat
        double pos = m.videoPosition() == null ? 0 : m.videoPosition();
        jdbc.update("""
                INSERT INTO video_watch_sessions (watch_session_id, user_id, session_id, resource_id, watched_seconds,
                    max_position, last_position, duration, completed, play_count, pause_count, seek_count, rate_changes,
                    last_rate, started_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT (watch_session_id) DO UPDATE SET
                    watched_seconds = video_watch_sessions.watched_seconds + EXCLUDED.watched_seconds,
                    max_position = GREATEST(video_watch_sessions.max_position, EXCLUDED.max_position),
                    last_position = EXCLUDED.last_position,
                    duration = COALESCE(EXCLUDED.duration, video_watch_sessions.duration),
                    completed = video_watch_sessions.completed OR EXCLUDED.completed,
                    play_count = video_watch_sessions.play_count + EXCLUDED.play_count,
                    pause_count = video_watch_sessions.pause_count + EXCLUDED.pause_count,
                    seek_count = video_watch_sessions.seek_count + EXCLUDED.seek_count,
                    rate_changes = video_watch_sessions.rate_changes + EXCLUDED.rate_changes,
                    last_rate = COALESCE(EXCLUDED.last_rate, video_watch_sessions.last_rate),
                    updated_at = EXCLUDED.updated_at
                """,
                m.watchSessionId(), m.userId(), m.sessionId(), m.resourceId(), watched, pos, pos, m.videoDuration(),
                m.type() == Enums.EventType.VIDEO_COMPLETE,
                m.type() == Enums.EventType.VIDEO_PLAY ? 1 : 0, m.type() == Enums.EventType.VIDEO_PAUSE ? 1 : 0,
                m.type() == Enums.EventType.VIDEO_SEEK ? 1 : 0, m.type() == Enums.EventType.VIDEO_RATE ? 1 : 0,
                m.playbackRate(), java.sql.Timestamp.from(m.occurredAt() != null ? m.occurredAt() : java.time.Instant.now()),
                java.sql.Timestamp.from(m.occurredAt() != null ? m.occurredAt() : java.time.Instant.now()));
    }
}
