package ma.isga.sth.config;

import ma.isga.sth.domain.Enums;
import ma.isga.sth.domain.Role;
import ma.isga.sth.domain.Source;
import ma.isga.sth.domain.User;
import ma.isga.sth.dto.ResourceDtos.ImportReport;
import ma.isga.sth.dto.ResourceDtos.ResourceUpsert;
import ma.isga.sth.repo.ResourceRepository;
import ma.isga.sth.repo.RoleRepository;
import ma.isga.sth.repo.SourceRepository;
import ma.isga.sth.repo.UserRepository;
import ma.isga.sth.service.ImportService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.io.ClassPathResource;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.io.InputStream;
import java.util.List;
import java.util.Locale;

/**
 * Initialisation au premier démarrage : compte administrateur, sources de référence et
 * catalogue initial curé (≈100 ressources dans 8 domaines, cf. §9 « Recommandation de démarrage »).
 */
@Component
public class DataSeeder implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(DataSeeder.class);

    private final AppProperties props;
    private final UserRepository users;
    private final RoleRepository roles;
    private final SourceRepository sources;
    private final ResourceRepository resources;
    private final ImportService importService;
    private final PasswordEncoder encoder;
    private final org.springframework.jdbc.core.JdbcTemplate jdbc;
    private final org.springframework.cache.CacheManager cacheManager;

    public DataSeeder(AppProperties props, UserRepository users, RoleRepository roles, SourceRepository sources,
                      ResourceRepository resources, ImportService importService, PasswordEncoder encoder,
                      org.springframework.jdbc.core.JdbcTemplate jdbc, org.springframework.cache.CacheManager cacheManager) {
        this.jdbc = jdbc;
        this.cacheManager = cacheManager;
        this.props = props;
        this.users = users;
        this.roles = roles;
        this.sources = sources;
        this.resources = resources;
        this.importService = importService;
        this.encoder = encoder;
    }

    @Override
    public void run(ApplicationArguments args) throws Exception {
        seedAdmin();
        seedApiSources();
        if (props.seed().enabled() && resources.count() == 0) {
            try (InputStream in = new ClassPathResource("seed/resources.json").getInputStream()) {
                List<ResourceUpsert> items = importService.parseJson(in);
                // Catalogue curé manuellement : actif d'emblée, une source (provenance) par élément
                int created = 0;
                var bySource = new java.util.LinkedHashMap<String, java.util.List<ResourceUpsert>>();
                for (ResourceUpsert item : items) {
                    bySource.computeIfAbsent(item.sourceName() == null ? "Catalogue curé" : item.sourceName(),
                            k -> new java.util.ArrayList<>()).add(item);
                }
                for (var e : bySource.entrySet()) {
                    ImportReport r = importService.ingest(e.getValue(), source(e.getKey()), Enums.JobKind.JSON, false, true, "seed");
                    created += r.created();
                }
                log.info("Catalogue initial importé : {} ressource(s)", created);
            }
        }
        // Vidéos lisibles dans le lecteur intégré (ajoutées aussi aux bases existantes ; doublons ignorés par URL)
        if (props.seed().enabled() && resources.countByResourceTypeAndEmbedUrlIsNotNull(Enums.ResourceType.VIDEO) == 0) {
            try (InputStream in = new ClassPathResource("seed/videos.json").getInputStream()) {
                ImportReport r = importService.ingest(importService.parseJson(in), source("YouTube"),
                        Enums.JobKind.JSON, false, true, "seed");
                log.info("Vidéos intégrées importées : {} créée(s), {} doublon(s)", r.created(), r.duplicates());
            }
        }
        // Catalogue complet (Excel « technologies informatiques ») : documentation officielle, cours, dépôts GitHub,
        // vidéos et certifications par sous-domaine. Importé une seule fois (marqueur : présence de certifications).
        if (props.seed().enabled() && resources.countByResourceType(Enums.ResourceType.CERTIFICATION) == 0) {
            try (InputStream in = new ClassPathResource("seed/catalog_v2.json").getInputStream()) {
                var bySource = new java.util.LinkedHashMap<String, java.util.List<ResourceUpsert>>();
                for (ResourceUpsert item : importService.parseJson(in)) {
                    bySource.computeIfAbsent(item.sourceName() == null ? "Catalogue curé" : item.sourceName(),
                            k -> new java.util.ArrayList<>()).add(item);
                }
                int created = 0, dups = 0, failed = 0;
                for (var e : bySource.entrySet()) {
                    ImportReport r = importService.ingest(e.getValue(), source(e.getKey()), Enums.JobKind.JSON, false, true, "seed");
                    created += r.created();
                    dups += r.duplicates();
                    failed += r.failed();
                }
                log.info("Catalogue complet importé : {} ressource(s) créée(s), {} doublon(s), {} échec(s)", created, dups, failed);
            }
        }
        backfillSourceUrls();
    }

    private void seedAdmin() {
        String email = props.admin().email().toLowerCase(Locale.ROOT);
        if (users.existsByEmailIgnoreCase(email)) return;
        if (props.admin().password() == null || props.admin().password().isBlank()) {
            log.warn("ADMIN_PASSWORD non défini : aucun compte administrateur créé");
            return;
        }
        User admin = new User();
        admin.setEmail(email);
        admin.setDisplayName("Administrateur");
        admin.setPasswordHash(encoder.encode(props.admin().password()));
        admin.setRole(roles.findByName(Role.ADMIN).orElseThrow());
        users.save(admin);
        log.info("Compte administrateur créé : {}", email);
    }

    /** Sources API désactivées par défaut : l'administrateur les active après vérification des conditions. */
    private void seedApiSources() {
        api("GitHub API", "GITHUB", "https://api.github.com", "topic:tutorial stars:>2000", 30,
                "https://docs.github.com/en/site-policy/github-terms/github-terms-of-service");
        api("YouTube API", "YOUTUBE", "https://www.googleapis.com/youtube/v3", "programming tutorial", 25,
                "https://developers.google.com/youtube/terms/api-services-terms-of-service");
        api("Stack Exchange API", "STACKEXCHANGE", "https://api.stackexchange.com", "python", 30,
                "https://stackoverflow.com/legal/api-terms-of-use");
    }

    private void api(String name, String connector, String baseUrl, String query, int quota, String terms) {
        if (sources.findByNameIgnoreCase(name).isPresent()) return;
        Source s = new Source();
        s.setName(name);
        s.setKind("API");
        s.setConnector(connector);
        s.setBaseUrl(baseUrl);
        s.setSyncQuery(query);
        s.setDailyQuota(quota);
        s.setSyncIntervalH(24);
        s.setEnabled(false);
        s.setAutoApprove(false);
        s.setTermsUrl(terms);
        sources.save(s);
    }

    private Source source(String name) {
        String n = name == null || name.isBlank() ? "Catalogue curé" : name;
        return sources.findByNameIgnoreCase(n).orElseGet(() -> {
            Source s = new Source();
            s.setName(n);
            s.setKind("MANUAL");
            return sources.save(s);
        });
    }

    /**
     * Les ressources importées avant l'ajout de la colonne source_url n'ont que l'URL canonique (normalisée :
     * « www. » et slash final retirés), qui ne fonctionne pas toujours dans un navigateur. On retrouve l'URL
     * d'origine exacte dans les fichiers du catalogue. Idempotent : ne touche que les lignes sans source_url.
     */
    private void backfillSourceUrls() {
        Integer missing = jdbc.queryForObject("select count(*) from resources where source_url is null", Integer.class);
        if (missing == null || missing == 0) return;
        int updated = 0;
        for (String file : List.of("seed/resources.json", "seed/videos.json", "seed/catalog_v2.json")) {
            try (InputStream in = new ClassPathResource(file).getInputStream()) {
                for (ResourceUpsert item : importService.parseJson(in)) {
                    if (item.canonicalUrl() == null) continue;
                    String raw = item.canonicalUrl().trim();
                    updated += jdbc.update("update resources set source_url = ? where canonical_url = ? and source_url is null",
                            raw, ma.isga.sth.service.Slugs.canonicalUrl(raw));
                }
            } catch (Exception e) {
                log.warn("Rattrapage des URL d'origine impossible pour {} : {}", file, e.getMessage());
            }
        }
        // les autres (ajouts manuels, connecteurs) : l'URL canonique reste l'URL ouverte
        jdbc.update("update resources set source_url = canonical_url where source_url is null");
        cacheManager.getCacheNames().forEach(n -> { var c = cacheManager.getCache(n); if (c != null) c.clear(); });
        log.info("URL d'origine rétablies pour {} ressource(s)", updated);
    }
}
