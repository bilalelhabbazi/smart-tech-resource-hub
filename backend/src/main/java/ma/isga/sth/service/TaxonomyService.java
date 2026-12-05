package ma.isga.sth.service;

import ma.isga.sth.config.CacheConfig;
import ma.isga.sth.domain.Category;
import ma.isga.sth.domain.Enums;
import ma.isga.sth.domain.Source;
import ma.isga.sth.domain.Technology;
import ma.isga.sth.dto.TaxonomyDtos.*;
import ma.isga.sth.repo.CareerRepository;
import ma.isga.sth.repo.CategoryRepository;
import ma.isga.sth.repo.DomainRepository;
import ma.isga.sth.repo.SourceRepository;
import ma.isga.sth.repo.TechnologyRepository;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.stream.Collectors;

@Service
public class TaxonomyService {
    private final CategoryRepository categories;
    private final TechnologyRepository technologies;
    private final SourceRepository sources;
    private final JdbcTemplate jdbc;
    private final AuditService audit;
    private final DomainRepository domains;
    private final CareerRepository careers;
    private final com.fasterxml.jackson.databind.ObjectMapper mapper = new com.fasterxml.jackson.databind.ObjectMapper();
    private volatile Guide guide;

    /** Alias de normalisation des noms de technologies (§4.1 Normalisation). */
    private static final Map<String, String> TECH_ALIASES = Map.ofEntries(
            Map.entry("js", "JavaScript"), Map.entry("javascript", "JavaScript"),
            Map.entry("ts", "TypeScript"), Map.entry("typescript", "TypeScript"),
            Map.entry("py", "Python"), Map.entry("python3", "Python"), Map.entry("python", "Python"),
            Map.entry("reactjs", "React"), Map.entry("react.js", "React"), Map.entry("react", "React"),
            Map.entry("node", "Node.js"), Map.entry("nodejs", "Node.js"), Map.entry("node.js", "Node.js"),
            Map.entry("spring-boot", "Spring Boot"), Map.entry("springboot", "Spring Boot"),
            Map.entry("postgres", "PostgreSQL"), Map.entry("postgresql", "PostgreSQL"),
            Map.entry("k8s", "Kubernetes"), Map.entry("kubernetes", "Kubernetes"),
            Map.entry("ml", "Machine Learning"), Map.entry("machine-learning", "Machine Learning"),
            Map.entry("deep-learning", "Deep Learning"), Map.entry("docker", "Docker"),
            Map.entry("java", "Java"), Map.entry("sql", "SQL"), Map.entry("security", "Sécurité"));

    public TaxonomyService(CategoryRepository categories, TechnologyRepository technologies, SourceRepository sources,
                           JdbcTemplate jdbc, AuditService audit, DomainRepository domains, CareerRepository careers) {
        this.domains = domains;
        this.careers = careers;
        this.categories = categories;
        this.technologies = technologies;
        this.sources = sources;
        this.jdbc = jdbc;
        this.audit = audit;
    }

    @Cacheable(cacheNames = CacheConfig.TAXONOMY, key = "'all'")
    @Transactional(readOnly = true)
    public Taxonomy taxonomy() {
        Map<Long, Long> counts = new HashMap<>();
        jdbc.query("select category_id, count(*) from resources where status = 'ACTIVE' and category_id is not null group by category_id",
                rs -> { counts.put(rs.getLong(1), rs.getLong(2)); });
        List<CategoryDto> cats = categories.findAll().stream()
                .sorted(Comparator.comparing(Category::getName))
                .map(c -> new CategoryDto(c.getId(), c.getName(), c.getSlug(), c.getDescription(), counts.getOrDefault(c.getId(), 0L)))
                .toList();
        List<TechnologyDto> techs = jdbc.query("""
                select t.id, t.name, t.slug from technologies t
                where exists (select 1 from resource_technologies rt join resources r on r.id = rt.resource_id
                              where rt.technology_id = t.id and r.status = 'ACTIVE')
                order by t.name""", (rs, i) -> new TechnologyDto(rs.getLong(1), rs.getString(2), rs.getString(3)));
        List<String> langs = jdbc.queryForList(
                "select distinct language from resources where status = 'ACTIVE' and language is not null order by 1", String.class);
        List<String> srcs = sources.findAll().stream().map(Source::getName).sorted().toList();
        return new Taxonomy(cats, techs,
                Arrays.stream(Enums.ResourceType.values()).map(Enum::name).toList(),
                Arrays.stream(Enums.Level.values()).map(Enum::name).toList(), langs, srcs);
    }

    // ------------------------------------------------------------------ catalogue Excel : domaines / métiers

    @Transactional(readOnly = true)
    public List<DomainDto> domains() {
        Map<Long, Map<String, Long>> byCat = new HashMap<>();
        jdbc.query("select category_id, resource_type, count(*) from resources "
                        + "where status = 'ACTIVE' and category_id is not null group by category_id, resource_type",
                rs -> { byCat.computeIfAbsent(rs.getLong(1), k -> new TreeMap<>()).put(rs.getString(2), rs.getLong(3)); });
        Map<Long, List<Category>> cats = categories.findAllWithDomain().stream()
                .filter(c -> c.getDomain() != null)
                .collect(Collectors.groupingBy(c -> c.getDomain().getId()));
        List<DomainDto> out = new ArrayList<>();
        for (var d : domains.findAllByOrderByPositionAsc()) {
            List<SubdomainDto> subs = cats.getOrDefault(d.getId(), List.of()).stream()
                    .sorted(Comparator.comparingInt(Category::getPosition).thenComparing(Category::getName))
                    .map(c -> {
                        Map<String, Long> tc = byCat.getOrDefault(c.getId(), Map.of());
                        long total = tc.values().stream().mapToLong(Long::longValue).sum();
                        return new SubdomainDto(c.getId(), c.getName(), c.getSlug(), c.getDescription(), split(c.getLanguages()),
                                split(c.getFrameworks()), split(c.getTools()), split(c.getCareers()), c.getLevelHint(), total, tc);
                    })
                    // anciennes catégories sans ressource masquées
                    .filter(sd -> sd.resourceCount() > 0 || sd.levelHint() != null)
                    .toList();
            long n = subs.stream().mapToLong(SubdomainDto::resourceCount).sum();
            out.add(new DomainDto(d.getId(), d.getName(), d.getSlug(), d.getDescription(), d.getKind(), n, subs));
        }
        return out;
    }

    @Transactional(readOnly = true)
    public DomainDto domain(String slug) {
        return domains().stream().filter(d -> d.slug().equals(slug)).findFirst()
                .orElseThrow(() -> ApiException.notFound("Domaine"));
    }

    @Transactional(readOnly = true)
    public List<CareerDto> careers() {
        Map<String, String> slugByName = categories.findAll().stream()
                .collect(Collectors.toMap(Category::getName, Category::getSlug, (a, b) -> a));
        return careers.findAllWithDomain().stream().map(c -> new CareerDto(c.getId(), c.getName(), c.getSlug(),
                c.getDomain() == null ? null : c.getDomain().getName(), c.getDomain() == null ? null : c.getDomain().getSlug(),
                c.getArea(), c.getMission(), c.getSkills(), split(c.getTechnologies()),
                c.getSubdomains() == null ? List.of() : Arrays.stream(c.getSubdomains().split("\\|")).map(String::trim)
                        .filter(s -> !s.isEmpty()).map(s -> new SubdomainRef(s, slugByName.getOrDefault(s, Slugs.slugify(s)))).toList(),
                c.getLevelHint())).toList();
    }

    public Guide guide() {
        Guide g = guide;
        if (g == null) {
            try (var in = new org.springframework.core.io.ClassPathResource("seed/guide.json").getInputStream()) {
                g = mapper.readValue(in, Guide.class);
            } catch (Exception e) {
                g = new Guide(List.of(), List.of());
            }
            guide = g;
        }
        return g;
    }

    static List<String> split(String s) {
        if (s == null || s.isBlank()) return List.of();
        return Arrays.stream(s.split(",")).map(String::trim).filter(x -> !x.isEmpty()).toList();
    }

    public List<TechnologyDto> allTechnologies() {
        return technologies.findAll().stream().sorted(Comparator.comparing(Technology::getName))
                .map(t -> new TechnologyDto(t.getId(), t.getName(), t.getSlug())).toList();
    }

    public static String normalizeTechName(String raw) {
        String t = raw.trim();
        return TECH_ALIASES.getOrDefault(t.toLowerCase(Locale.ROOT), t);
    }

    @Transactional
    public Technology resolveTechnology(String raw) {
        String name = normalizeTechName(raw);
        return technologies.findByNameIgnoreCase(name)
                .or(() -> technologies.findBySlug(Slugs.slugify(name)))
                .orElseGet(() -> {
                    Technology t = new Technology();
                    t.setName(name);
                    t.setSlug(Slugs.slugify(name));
                    return technologies.save(t);
                });
    }

    @Transactional
    public Set<Technology> resolveTechnologies(Collection<String> names) {
        if (names == null) return new HashSet<>();
        return names.stream().filter(n -> n != null && !n.isBlank()).map(this::resolveTechnology)
                .collect(Collectors.toCollection(HashSet::new));
    }

    @Transactional
    public Category resolveCategory(String name) {
        if (name == null || name.isBlank()) return null;
        String n = name.trim();
        return categories.findByNameIgnoreCase(n).orElseGet(() -> {
            Category c = new Category();
            c.setName(n);
            c.setSlug(Slugs.slugify(n));
            return categories.save(c);
        });
    }

    @Transactional
    public Source resolveSource(String name) {
        if (name == null || name.isBlank()) return null;
        return sources.findByNameIgnoreCase(name.trim()).orElseGet(() -> {
            Source s = new Source();
            s.setName(name.trim());
            s.setKind("MANUAL");
            return sources.save(s);
        });
    }

    // ---------------------------------------------------------------- administration
    @CacheEvict(cacheNames = CacheConfig.TAXONOMY, allEntries = true)
    @Transactional
    public CategoryDto createCategory(NamedRequest req) {
        if (categories.findByNameIgnoreCase(req.name().trim()).isPresent()) throw ApiException.conflict("Catégorie existante");
        Category c = new Category();
        c.setName(req.name().trim());
        c.setSlug(Slugs.slugify(req.name()));
        c.setDescription(req.description());
        categories.save(c);
        audit.log("CATEGORY_CREATE", c.getName(), null);
        return new CategoryDto(c.getId(), c.getName(), c.getSlug(), c.getDescription(), 0);
    }

    @CacheEvict(cacheNames = CacheConfig.TAXONOMY, allEntries = true)
    @Transactional
    public CategoryDto updateCategory(Long id, NamedRequest req) {
        Category c = categories.findById(id).orElseThrow(() -> ApiException.notFound("Catégorie"));
        c.setName(req.name().trim());
        c.setSlug(Slugs.slugify(req.name()));
        c.setDescription(req.description());
        audit.log("CATEGORY_UPDATE", c.getName(), null);
        return new CategoryDto(c.getId(), c.getName(), c.getSlug(), c.getDescription(), 0);
    }

    @CacheEvict(cacheNames = CacheConfig.TAXONOMY, allEntries = true)
    @Transactional
    public void deleteCategory(Long id) {
        Integer used = jdbc.queryForObject("select count(*) from resources where category_id = ?", Integer.class, id);
        if (used != null && used > 0) throw ApiException.conflict("Catégorie utilisée par " + used + " ressource(s)");
        categories.deleteById(id);
        audit.log("CATEGORY_DELETE", String.valueOf(id), null);
    }

    @CacheEvict(cacheNames = CacheConfig.TAXONOMY, allEntries = true)
    @Transactional
    public TechnologyDto createTechnology(NamedRequest req) {
        Technology t = resolveTechnology(req.name());
        audit.log("TECHNOLOGY_CREATE", t.getName(), null);
        return new TechnologyDto(t.getId(), t.getName(), t.getSlug());
    }

    @CacheEvict(cacheNames = CacheConfig.TAXONOMY, allEntries = true)
    @Transactional
    public void deleteTechnology(Long id) {
        jdbc.update("delete from resource_technologies where technology_id = ?", id);
        jdbc.update("delete from user_preferred_technologies where technology_id = ?", id);
        technologies.deleteById(id);
        audit.log("TECHNOLOGY_DELETE", String.valueOf(id), null);
    }

    public List<SourceDto> listSources() {
        return sources.findAll().stream().sorted(Comparator.comparing(Source::getName)).map(TaxonomyService::toDto).toList();
    }

    @CacheEvict(cacheNames = CacheConfig.TAXONOMY, allEntries = true)
    @Transactional
    public SourceDto upsertSource(Long id, SourceUpsert req) {
        Source s = id == null ? new Source() : sources.findById(id).orElseThrow(() -> ApiException.notFound("Source"));
        s.setName(req.name().trim());
        s.setKind(req.kind());
        s.setConnector(req.connector());
        s.setBaseUrl(req.baseUrl());
        s.setEnabled(req.enabled());
        s.setSyncQuery(req.syncQuery());
        if (req.syncIntervalH() != null) s.setSyncIntervalH(Math.max(1, req.syncIntervalH()));
        if (req.dailyQuota() != null) s.setDailyQuota(Math.max(1, req.dailyQuota()));
        s.setAutoApprove(req.autoApprove());
        s.setTermsUrl(req.termsUrl());
        sources.save(s);
        audit.log(id == null ? "SOURCE_CREATE" : "SOURCE_UPDATE", s.getName(), req.toString());
        return toDto(s);
    }

    static SourceDto toDto(Source s) {
        return new SourceDto(s.getId(), s.getName(), s.getKind(), s.getConnector(), s.getBaseUrl(), s.isEnabled(),
                s.getSyncQuery(), s.getSyncIntervalH(), s.getDailyQuota(), s.isAutoApprove(), s.getLastSyncAt(), s.getTermsUrl());
    }
}
