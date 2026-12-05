package ma.isga.sth.service;

import ma.isga.sth.config.AppProperties;
import ma.isga.sth.domain.*;
import ma.isga.sth.dto.AuthDtos.UserDto;
import ma.isga.sth.dto.ResourceDtos.PageResponse;
import ma.isga.sth.dto.ResourceDtos.ResourceCard;
import ma.isga.sth.dto.UserDtos.*;
import ma.isga.sth.repo.*;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.stream.Collectors;

@Service
public class UserService {
    private final UserRepository users;
    private final UserPreferenceRepository prefs;
    private final UserEventRepository events;
    private final SearchLogRepository searches;
    private final FavoriteRepository favorites;
    private final RatingRepository ratings;
    private final ResourceProgressRepository progress;
    private final ResourceRepository resources;
    private final TaxonomyService taxonomy;
    private final AuthService auth;
    private final AppProperties props;

    public UserService(UserRepository users, UserPreferenceRepository prefs, UserEventRepository events,
                       SearchLogRepository searches, FavoriteRepository favorites, RatingRepository ratings,
                       ResourceProgressRepository progress, ResourceRepository resources, TaxonomyService taxonomy,
                       AuthService auth, AppProperties props) {
        this.users = users;
        this.prefs = prefs;
        this.events = events;
        this.searches = searches;
        this.favorites = favorites;
        this.ratings = ratings;
        this.progress = progress;
        this.resources = resources;
        this.taxonomy = taxonomy;
        this.auth = auth;
        this.props = props;
    }

    @Transactional(readOnly = true)
    public UserDto me(Long userId) {
        return auth.toDto(users.findById(userId).orElseThrow(() -> ApiException.notFound("Utilisateur")));
    }

    @Transactional
    public UserDto updateProfile(Long userId, ProfileUpdate req) {
        User u = users.findById(userId).orElseThrow(() -> ApiException.notFound("Utilisateur"));
        if (req.displayName() != null && !req.displayName().isBlank()) u.setDisplayName(req.displayName().trim());
        return auth.toDto(u);
    }

    @Transactional(readOnly = true)
    public Preferences preferences(Long userId) {
        return prefs.findById(userId).map(UserService::toDto)
                .orElse(new Preferences(null, Set.of(), Set.of(), null, false, true, null));
    }

    /** Onboarding facultatif et mise à jour des préférences (démarrage à froid). */
    @Transactional
    public Preferences savePreferences(Long userId, Preferences req) {
        UserPreference p = prefs.findById(userId).orElseGet(() -> {
            UserPreference n = new UserPreference();
            n.setUserId(userId);
            return n;
        });
        p.setLevel(req.level());
        p.setGoals(req.goals());
        p.setCareer(req.career() == null || req.career().isBlank() ? null : req.career().trim());
        p.setOnboardingDone(true);
        p.setTrackingOptIn(req.trackingOptIn());
        p.setLanguages(req.languages() == null ? new HashSet<>() : req.languages().stream()
                .filter(Objects::nonNull).map(l -> l.toLowerCase(Locale.ROOT)).limit(10).collect(Collectors.toCollection(HashSet::new)));
        p.setTechnologies(taxonomy.resolveTechnologies(req.technologies() == null ? List.of()
                : req.technologies().stream().limit(30).toList()));
        prefs.save(p);
        return toDto(p);
    }

    @Transactional(readOnly = true)
    public PageResponse<HistoryItem> history(Long userId, int page, int size) {
        Page<UserEvent> p = events.findByUserIdOrderByCreatedAtDesc(userId, PageRequest.of(page, Math.min(size, 100)));
        Set<Long> ids = p.getContent().stream().map(UserEvent::getResourceId).filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, ResourceCard> cards = resources.findAllDetailedByIdIn(ids).stream()
                .collect(Collectors.toMap(Resource::getId, ResourceMapper::toCard));
        List<HistoryItem> items = p.getContent().stream()
                .filter(e -> e.getEventType() != Enums.EventType.IMPRESSION)
                .map(e -> new HistoryItem(e.getId(), e.getEventType().name(),
                        e.getResourceId() == null ? null : cards.get(e.getResourceId()), e.getCreatedAt()))
                .toList();
        return new PageResponse<>(items, p.getNumber(), p.getSize(), p.getTotalElements(), p.getTotalPages());
    }

    /** Droit à l'effacement de l'historique (événements + recherches). */
    @Transactional
    public int deleteHistory(Long userId) {
        int n = events.deleteByUserId(userId);
        n += searches.deleteByUserId(userId);
        return n;
    }

    @Transactional(readOnly = true)
    public MyData myData(Long userId) {
        return new MyData(me(userId), preferences(userId),
                favorites.findResourceIdsByUserId(userId).size(),
                0, events.findByUserIdOrderByCreatedAtDesc(userId, PageRequest.of(0, 1)).getTotalElements(),
                List.of("Les événements d'interaction sont conservés " + props.privacy().eventRetentionDays() + " jours.",
                        "Vous pouvez supprimer votre historique ou votre compte à tout moment depuis votre profil.",
                        "Les clics sortants ne permettent pas de connaître le temps passé sur le site tiers."));
    }

    /** Suppression du compte et de toutes les données associées (cascade en base). */
    @Transactional
    public void deleteAccount(Long userId) {
        User u = users.findById(userId).orElseThrow(() -> ApiException.notFound("Utilisateur"));
        if (u.isAdmin()) throw ApiException.badRequest("Un compte administrateur ne peut pas être supprimé ici");
        events.deleteByUserId(userId);
        searches.deleteByUserId(userId);
        favorites.deleteByUserId(userId);
        ratings.deleteByUserId(userId);
        progress.deleteByUserId(userId);
        prefs.findById(userId).ifPresent(prefs::delete);
        users.delete(u);
    }

    static Preferences toDto(UserPreference p) {
        return new Preferences(p.getLevel(),
                p.getTechnologies().stream().map(Technology::getName).collect(Collectors.toCollection(TreeSet::new)),
                new TreeSet<>(p.getLanguages()), p.getGoals(), p.isOnboardingDone(), p.isTrackingOptIn(), p.getCareer());
    }
}
