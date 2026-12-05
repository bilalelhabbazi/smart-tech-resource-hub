package ma.isga.sth.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.core.instrument.MeterRegistry;
import ma.isga.sth.config.AppProperties;
import ma.isga.sth.domain.Enums;
import ma.isga.sth.dto.EventDtos.EventMessage;
import ma.isga.sth.dto.EventDtos.EventRequest;
import ma.isga.sth.repo.UserPreferenceRepository;
import ma.isga.sth.security.CurrentUser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/**
 * Point d'entrée du tracking. Si Kafka est actif, l'événement est publié dans le topic
 * {@code sth.user-events} puis persisté par {@link EventConsumer} ; sinon il est persisté directement.
 */
@Service
public class EventService {
    private static final Logger log = LoggerFactory.getLogger(EventService.class);

    /** Signaux passifs : non collectés si l'utilisateur a refusé le suivi. */
    private static final Set<Enums.EventType> PASSIVE = EnumSet.of(
            Enums.EventType.IMPRESSION, Enums.EventType.VIEW, Enums.EventType.CLICK, Enums.EventType.SEARCH,
            Enums.EventType.OUTBOUND_CLICK, Enums.EventType.RECO_CLICK, Enums.EventType.VIDEO_PLAY,
            Enums.EventType.VIDEO_PAUSE, Enums.EventType.VIDEO_SEEK, Enums.EventType.VIDEO_PROGRESS,
            Enums.EventType.VIDEO_COMPLETE, Enums.EventType.VIDEO_RATE, Enums.EventType.DOC_READ,
            Enums.EventType.REPO_FILE_VIEW);

    private final AppProperties props;
    private final KafkaTemplate<String, String> kafka;
    private final ObjectMapper mapper;
    private final EventPersister persister;
    private final UserPreferenceRepository prefs;
    private final MeterRegistry metrics;

    public EventService(AppProperties props, KafkaTemplate<String, String> kafka, ObjectMapper mapper,
                        EventPersister persister, UserPreferenceRepository prefs, MeterRegistry metrics) {
        this.props = props;
        this.kafka = kafka;
        this.mapper = mapper;
        this.persister = persister;
        this.prefs = prefs;
        this.metrics = metrics;
    }

    public UUID record(EventRequest req, String sessionId) {
        Long userId = CurrentUser.id().orElse(null);
        return publish(new EventMessage(UUID.randomUUID(), userId, sessionId, req.resourceId(), req.type(), req.slot(),
                req.requestId(), null, null, req.position(), req.dwellMs(), req.value(), req.metadata(), false, Instant.now(),
                req.watchSessionId(), req.videoPosition(), req.videoDuration(), req.playbackRate(), req.seekFrom()));
    }

    /** Événement généré côté serveur (favori, note, progression, recherche). */
    public void recordServerEvent(Enums.EventType type, Long resourceId, String sessionId, Double value, String metadata) {
        Long userId = CurrentUser.id().orElse(null);
        publish(new EventMessage(UUID.randomUUID(), userId, sessionId, resourceId, type, null, null, null, null,
                null, null, value, metadata == null ? null : metadata.substring(0, Math.min(metadata.length(), 500)),
                false, Instant.now(), null, null, null, null, null));
    }

    UUID publish(EventMessage m) {
        if (m.userId() != null && PASSIVE.contains(m.type())) {
            boolean optIn = prefs.findById(m.userId()).map(p -> p.isTrackingOptIn()).orElse(true);
            if (!optIn) return m.eventId();
        }
        metrics.counter("sth_events_total", "type", m.type().name()).increment();
        if (props.kafka().enabled()) {
            try {
                String key = m.userId() != null ? "u" + m.userId() : "s" + m.sessionId();
                kafka.send(props.kafka().eventsTopic(), key, mapper.writeValueAsString(m)).get(3, TimeUnit.SECONDS);
                return m.eventId();
            } catch (Exception e) {
                metrics.counter("sth_events_kafka_fallback_total").increment();
                log.warn("Publication Kafka impossible ({}), persistance directe", e.getMessage());
            }
        }
        persister.persist(m);
        return m.eventId();
    }
}
