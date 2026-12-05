package ma.isga.sth.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import ma.isga.sth.domain.Enums;

import java.time.Instant;
import java.util.UUID;

public final class EventDtos {
    private EventDtos() {}

    /** Événement envoyé par le frontend. L'utilisateur est déduit du JWT côté serveur, jamais du corps. */
    public record EventRequest(
            @NotNull Enums.EventType type,
            Long resourceId,
            @Size(max = 30) String slot,
            UUID requestId,
            Integer position,
            Long dwellMs,
            Double value,
            @Size(max = 1000) String metadata,
            // Champs du lecteur vidéo (facultatifs)
            UUID watchSessionId,
            @PositiveOrZero Double videoPosition,
            @PositiveOrZero Double videoDuration,
            @PositiveOrZero Double playbackRate,
            @PositiveOrZero Double seekFrom) {}

    /** Message publié dans Kafka (topic sth.user-events). */
    public record EventMessage(
            UUID eventId, Long userId, String sessionId, Long resourceId, Enums.EventType type, String slot,
            UUID requestId, String modelName, String modelVersion, Integer position, Long dwellMs, Double value,
            String metadata, boolean synthetic, Instant occurredAt,
            UUID watchSessionId, Double videoPosition, Double videoDuration, Double playbackRate, Double seekFrom) {}
}
