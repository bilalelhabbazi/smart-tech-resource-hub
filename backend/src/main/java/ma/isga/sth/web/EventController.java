package ma.isga.sth.web;

import jakarta.validation.Valid;
import ma.isga.sth.domain.Enums;
import ma.isga.sth.dto.EventDtos.EventRequest;
import ma.isga.sth.service.ApiException;
import ma.isga.sth.security.CurrentUser;
import ma.isga.sth.service.EventService;
import ma.isga.sth.service.InteractionService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.EnumSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** POST /api/events — enregistrement d'une interaction (tracking). */
@RestController
@RequestMapping("/api/events")
public class EventController {
    /** Événements que le client peut émettre ; les autres sont générés côté serveur. */
    private static final Set<Enums.EventType> CLIENT_EVENTS = EnumSet.of(Enums.EventType.VIEW, Enums.EventType.CLICK,
            Enums.EventType.RECO_CLICK, Enums.EventType.OUTBOUND_CLICK, Enums.EventType.SHARE, Enums.EventType.IMPRESSION,
            Enums.EventType.VIDEO_PLAY, Enums.EventType.VIDEO_PAUSE, Enums.EventType.VIDEO_SEEK,
            Enums.EventType.VIDEO_PROGRESS, Enums.EventType.VIDEO_COMPLETE, Enums.EventType.VIDEO_RATE,
            Enums.EventType.DOC_READ, Enums.EventType.REPO_FILE_VIEW);

    private final EventService events;
    private final InteractionService interactions;

    public EventController(EventService events, InteractionService interactions) {
        this.events = events;
        this.interactions = interactions;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.ACCEPTED)
    public Map<String, UUID> track(@Valid @RequestBody EventRequest req,
                                   @RequestHeader(value = "X-Session-Id", required = false) String sessionId) {
        if (!CLIENT_EVENTS.contains(req.type())) throw ApiException.badRequest("Type d'événement non autorisé côté client");
        String sid = sessionId == null ? null : sessionId.substring(0, Math.min(64, sessionId.length()));
        UUID id = events.record(req, sid);
        // Lecteur vidéo : la progression de l'utilisateur suit la position la plus avancée
        if (req.resourceId() != null && req.videoPosition() != null && req.videoDuration() != null && req.videoDuration() > 0
                && (req.type() == Enums.EventType.VIDEO_PROGRESS || req.type() == Enums.EventType.VIDEO_PAUSE
                || req.type() == Enums.EventType.VIDEO_COMPLETE)) {
            int pct = req.type() == Enums.EventType.VIDEO_COMPLETE ? 100
                    : (int) Math.round(100 * req.videoPosition() / req.videoDuration());
            CurrentUser.id().ifPresent(uid -> interactions.syncVideoProgress(uid, req.resourceId(), pct));
        }
        // Lecteur de documentation : progression = défilement atteint (≥ 90 % et ≥ 30 s de lecture = terminé)
        if (req.type() == Enums.EventType.DOC_READ && req.resourceId() != null && req.value() != null) {
            int scrolled = (int) Math.round(Math.max(0, Math.min(100, req.value())));
            int pct = scrolled >= 90 && req.dwellMs() != null && req.dwellMs() < 30_000 ? 80 : scrolled;
            if (pct >= 10) CurrentUser.id().ifPresent(uid -> interactions.syncVideoProgress(uid, req.resourceId(), pct));
        }
        return Map.of("eventId", id);
    }
}
