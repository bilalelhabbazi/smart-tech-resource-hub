package ma.isga.sth.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import ma.isga.sth.config.CacheConfig;
import ma.isga.sth.domain.*;
import ma.isga.sth.dto.ResourceDtos.ImportReport;
import ma.isga.sth.dto.ResourceDtos.ResourceUpsert;
import ma.isga.sth.repo.IngestionJobRepository;
import ma.isga.sth.repo.ResourceRepository;
import ma.isga.sth.security.CurrentUser;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Pipeline d'ingestion (§4.1) : extraction → normalisation → nettoyage (doublons, URL, champs obligatoires)
 * → validation (provenance, licence) → stockage, avec journal d'exécution par job.
 */
@Service
public class ImportService {
    private static final Logger log = LoggerFactory.getLogger(ImportService.class);

    private final ResourceRepository resources;
    private final IngestionJobRepository jobs;
    private final ResourceService resourceService;
    private final TransactionTemplate tx;
    private final Validator validator;
    private final ObjectMapper mapper;
    private final AuditService audit;

    public ImportService(ResourceRepository resources, IngestionJobRepository jobs, ResourceService resourceService,
                         TransactionTemplate tx, Validator validator, ObjectMapper mapper, AuditService audit) {
        this.resources = resources;
        this.jobs = jobs;
        this.resourceService = resourceService;
        this.tx = tx;
        this.validator = validator;
        this.mapper = mapper.copy().configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
        this.audit = audit;
    }

    // ---------------------------------------------------------------- parsing
    public List<ResourceUpsert> parseJson(InputStream in) throws IOException {
        return mapper.readValue(in, new TypeReference<List<ResourceUpsert>>() {});
    }

    /**
     * CSV attendu (en-tête obligatoire, séparateur virgule, listes séparées par « ; ») :
     * title,description,url,type,category,technologies,level,language,duration,author,publisher,
     * published_at,license,license_status,tags,source,external_id
     */
    public List<ResourceUpsert> parseCsv(InputStream in) throws IOException {
        List<ResourceUpsert> out = new ArrayList<>();
        try (Reader r = new InputStreamReader(in, StandardCharsets.UTF_8);
             CSVParser p = CSVFormat.DEFAULT.builder().setHeader().setSkipHeaderRecord(true)
                     .setIgnoreHeaderCase(true).setTrim(true).setIgnoreEmptyLines(true).build().parse(r)) {
            for (CSVRecord rec : p) {
                out.add(new ResourceUpsert(
                        get(rec, "title"), get(rec, "description"), get(rec, "url"), null, null,
                        parseEnum(Enums.ResourceType.class, get(rec, "type")), get(rec, "category"),
                        parseEnum(Enums.Level.class, get(rec, "level")), get(rec, "language"),
                        parseInt(get(rec, "duration")), get(rec, "author"), get(rec, "publisher"),
                        parseDate(get(rec, "published_at")), get(rec, "license"),
                        parseEnum(Enums.LicenseStatus.class, get(rec, "license_status")), null, null,
                        splitList(get(rec, "technologies")), splitList(get(rec, "tags")),
                        get(rec, "source"), get(rec, "external_id"), null));
            }
        }
        return out;
    }

    // ---------------------------------------------------------------- ingestion
    @CacheEvict(cacheNames = CacheConfig.TAXONOMY, allEntries = true)
    public ImportReport ingest(List<ResourceUpsert> items, Source source, Enums.JobKind kind, boolean dryRun,
                               boolean autoApprove, String triggeredBy) {
        IngestionJob job = new IngestionJob();
        job.setKind(kind);
        job.setSource(source);
        job.setDryRun(dryRun);
        job.setTriggeredBy(triggeredBy != null ? triggeredBy : CurrentUser.get().map(u -> u.email()).orElse("system"));
        job.setItemsFound(items.size());
        jobs.save(job);

        List<String> errors = new ArrayList<>();
        Set<String> batchUrls = new HashSet<>();
        int created = 0, updated = 0, dups = 0, failed = 0;

        for (int i = 0; i < items.size(); i++) {
            ResourceUpsert raw = items.get(i);
            String label = "#" + (i + 1) + (raw.title() != null ? " « " + abbreviate(raw.title()) + " »" : "");
            try {
                ResourceUpsert item = normalize(raw, source, autoApprove);
                Set<ConstraintViolation<ResourceUpsert>> violations = validator.validate(item);
                if (!violations.isEmpty()) {
                    failed++;
                    String msg = label + " invalide : " + violations.stream()
                            .map(v -> v.getPropertyPath() + " " + v.getMessage()).collect(Collectors.joining(", "));
                    errors.add(msg);
                    job.appendLog(msg);
                    continue;
                }
                if (!batchUrls.add(item.canonicalUrl())) {
                    dups++;
                    job.appendLog(label + " doublon dans le fichier (" + item.canonicalUrl() + ")");
                    continue;
                }
                Outcome o = dryRun ? simulate(item, source) : tx.execute(s -> upsert(item, source, raw.canonicalUrl()));
                switch (o) {
                    case CREATED -> created++;
                    case UPDATED -> updated++;
                    case DUPLICATE -> { dups++; job.appendLog(label + " doublon (URL déjà présente)"); }
                }
            } catch (Exception e) {
                failed++;
                String msg = label + " erreur : " + e.getMessage();
                errors.add(msg);
                job.appendLog(msg);
                log.debug("Import item failed", e);
            }
        }

        job.setItemsCreated(created);
        job.setItemsUpdated(updated);
        job.setItemsDuplicates(dups);
        job.setItemsFailed(failed);
        job.setFinishedAt(Instant.now());
        job.setStatus(failed == 0 ? Enums.JobStatus.SUCCESS : (created + updated > 0 ? Enums.JobStatus.PARTIAL : Enums.JobStatus.FAILED));
        jobs.save(job);
        if (!dryRun && kind != Enums.JobKind.API_SYNC) {
            audit.log("RESOURCE_IMPORT", kind.name(), "créées=" + created + " maj=" + updated + " doublons=" + dups + " échecs=" + failed);
        }
        return new ImportReport(job.getId(), dryRun, items.size(), created, updated, dups, failed,
                errors.stream().limit(100).toList());
    }

    /** Journalise un échec de récupération (API indisponible, quota dépassé, clé manquante…). */
    public IngestionJob recordFailure(Source source, Enums.JobKind kind, String message, String triggeredBy) {
        IngestionJob job = new IngestionJob();
        job.setKind(kind);
        job.setSource(source);
        job.setStatus(Enums.JobStatus.FAILED);
        job.setTriggeredBy(triggeredBy != null ? triggeredBy : "system");
        job.appendLog("Échec : " + message);
        job.setFinishedAt(Instant.now());
        return jobs.save(job);
    }

    enum Outcome { CREATED, UPDATED, DUPLICATE }

    private Outcome simulate(ResourceUpsert item, Source source) {
        if (source != null && item.externalId() != null && resources.findBySourceAndExternalId(source, item.externalId()).isPresent())
            return Outcome.UPDATED;
        return resources.findByCanonicalUrl(item.canonicalUrl()).isPresent() ? Outcome.DUPLICATE : Outcome.CREATED;
    }

    private Outcome upsert(ResourceUpsert item, Source source, String rawUrl) {
        Optional<Resource> existing = Optional.empty();
        if (source != null && item.externalId() != null) {
            existing = resources.findBySourceAndExternalId(source, item.externalId());
        }
        if (existing.isPresent()) {
            // Synchronisation : on met à jour les métadonnées mais on conserve la décision de l'administrateur (statut)
            Resource r = existing.get();
            Enums.ResourceStatus keep = r.getStatus();
            resourceService.apply(r, item, item.canonicalUrl(), rawUrl);
            r.setStatus(keep);
            r.setLastCheckedAt(Instant.now());
            return Outcome.UPDATED;
        }
        if (resources.findByCanonicalUrl(item.canonicalUrl()).isPresent()) return Outcome.DUPLICATE;
        Resource r = new Resource();
        resourceService.apply(r, item, item.canonicalUrl(), rawUrl);
        if (source != null) r.setSource(source);
        r.setCollectedAt(Instant.now());
        r.setLastCheckedAt(Instant.now());
        if (r.getStatus() == Enums.ResourceStatus.ACTIVE) ResourceService.validateForActivation(r);
        resources.save(r);
        return Outcome.CREATED;
    }

    /** Normalisation : URL canonique, langue, technologies, statut initial selon la politique de la source. */
    ResourceUpsert normalize(ResourceUpsert in, Source source, boolean autoApprove) {
        String url = Slugs.canonicalUrl(in.canonicalUrl());
        Set<String> techs = in.technologies() == null ? Set.of() : in.technologies().stream()
                .filter(t -> t != null && !t.isBlank()).map(TaxonomyService::normalizeTechName)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        Enums.ResourceStatus status = in.status() != null ? in.status()
                : (autoApprove ? Enums.ResourceStatus.ACTIVE : Enums.ResourceStatus.PENDING_REVIEW);
        String lang = in.language() == null || in.language().isBlank() ? guessLanguage(in) : in.language().trim().toLowerCase(Locale.ROOT);
        String desc = in.description() == null ? null : in.description().replaceAll("\\s+", " ").trim();
        return new ResourceUpsert(in.title() == null ? null : in.title().replaceAll("\\s+", " ").trim(), desc, url,
                in.embedUrl(), in.thumbnailUrl(), in.resourceType(), in.category(), in.level(), lang,
                in.estimatedDuration(), in.author(), in.publisher(), in.publishedAt(), in.license(),
                in.licenseStatus() == null ? Enums.LicenseStatus.TO_VERIFY : in.licenseStatus(), in.attribution(),
                in.usageNotes(), techs, in.tags(),
                source != null ? source.getName() : (in.sourceName() == null ? "Import manuel" : in.sourceName()),
                in.externalId(), status);
    }

    /** Détection de langue très simple (FR/EN) à partir de mots fréquents ; à remplacer par un modèle si besoin. */
    static String guessLanguage(ResourceUpsert in) {
        String text = ((in.title() == null ? "" : in.title()) + " " + (in.description() == null ? "" : in.description()))
                .toLowerCase(Locale.ROOT);
        int fr = 0, en = 0;
        for (String w : text.split("[^a-zàâçéèêëîïôûùüÿœ]+")) {
            switch (w) {
                case "le", "la", "les", "des", "une", "pour", "avec", "et", "du", "en", "sur", "apprendre", "cours" -> fr++;
                case "the", "and", "for", "with", "to", "of", "learn", "how", "your", "guide" -> en++;
                default -> { }
            }
        }
        if (fr == 0 && en == 0) return null;
        return fr > en ? "fr" : "en";
    }

    private static String get(CSVRecord r, String col) {
        if (!r.isMapped(col)) return null;
        String v = r.get(col);
        return v == null || v.isBlank() ? null : v.trim();
    }

    private static Set<String> splitList(String v) {
        if (v == null) return Set.of();
        return Arrays.stream(v.split("[;|]")).map(String::trim).filter(s -> !s.isEmpty())
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    private static Integer parseInt(String v) {
        try { return v == null ? null : Integer.parseInt(v.replaceAll("[^0-9]", "")); } catch (NumberFormatException e) { return null; }
    }

    private static LocalDate parseDate(String v) {
        try { return v == null ? null : LocalDate.parse(v.length() > 10 ? v.substring(0, 10) : v); } catch (Exception e) { return null; }
    }

    static <E extends Enum<E>> E parseEnum(Class<E> type, String v) {
        if (v == null) return null;
        String n = v.trim().toUpperCase(Locale.ROOT).replace('-', '_').replace(' ', '_');
        Map<String, String> aliases = Map.of("DOC", "DOCUMENTATION", "REPO", "REPOSITORY", "TUTORIAL", "ARTICLE",
                "DEBUTANT", "BEGINNER", "INTERMEDIAIRE", "INTERMEDIATE", "AVANCE", "ADVANCED", "PLAYLIST", "VIDEO");
        n = aliases.getOrDefault(n, n);
        try { return Enum.valueOf(type, n); } catch (IllegalArgumentException e) { return null; }
    }

    private static String abbreviate(String s) {
        return s.length() > 60 ? s.substring(0, 57) + "…" : s;
    }
}
