package ma.isga.sth.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.core.instrument.MeterRegistry;
import ma.isga.sth.dto.EventDtos.EventMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/** Consommateur Kafka : valide, transforme et persiste les événements de manière idempotente. */
@Component
@ConditionalOnProperty(prefix = "app.kafka", name = "enabled", havingValue = "true")
public class EventConsumer {
    private static final Logger log = LoggerFactory.getLogger(EventConsumer.class);
    private final ObjectMapper mapper;
    private final EventPersister persister;
    private final MeterRegistry metrics;

    public EventConsumer(ObjectMapper mapper, EventPersister persister, MeterRegistry metrics) {
        this.mapper = mapper;
        this.persister = persister;
        this.metrics = metrics;
    }

    @KafkaListener(topics = "${app.kafka.events-topic}", groupId = "sth-event-persister", concurrency = "2")
    public void onEvent(String payload) {
        try {
            EventMessage m = mapper.readValue(payload, EventMessage.class);
            boolean saved = persister.persist(m);
            metrics.counter("sth_events_consumed_total", "result", saved ? "saved" : "skipped").increment();
        } catch (Exception e) {
            metrics.counter("sth_events_consumed_total", "result", "invalid").increment();
            log.warn("Événement invalide ignoré : {}", e.getMessage());
        }
    }
}
