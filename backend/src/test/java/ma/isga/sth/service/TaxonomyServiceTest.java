package ma.isga.sth.service;

import ma.isga.sth.domain.Career;
import ma.isga.sth.domain.Category;
import ma.isga.sth.domain.Domain;
import ma.isga.sth.dto.TaxonomyDtos.CareerDto;
import ma.isga.sth.dto.TaxonomyDtos.DomainDto;
import ma.isga.sth.dto.TaxonomyDtos.Guide;
import ma.isga.sth.repo.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;

import java.sql.ResultSet;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/** Domaines, sous-domaines, métiers et guide issus du catalogue Excel. */
class TaxonomyServiceTest {
    private CategoryRepository categories;
    private DomainRepository domains;
    private CareerRepository careers;
    private JdbcTemplate jdbc;
    private TaxonomyService service;

    private Domain data;
    private Domain dev;

    @BeforeEach
    void setUp() {
        categories = mock(CategoryRepository.class);
        domains = mock(DomainRepository.class);
        careers = mock(CareerRepository.class);
        jdbc = mock(JdbcTemplate.class);
        service = new TaxonomyService(categories, mock(TechnologyRepository.class), mock(SourceRepository.class), jdbc,
                mock(AuditService.class), domains, careers);
        data = domain(1L, "Data, Big Data & IA", "data-big-data-and-ia", 0);
        dev = domain(2L, "Développement logiciel", "developpement-logiciel", 1);
        when(domains.findAllByOrderByPositionAsc()).thenReturn(List.of(data, dev));
    }

    @Test
    void domainsGroupSubdomainsInCatalogueOrderWithResourceCounts() throws Exception {
        Category ml = category(10L, "Machine Learning", "machine-learning", data, 2, "Intermédiaire → Avancé");
        ml.setLanguages("Python, R");
        ml.setTools("Jupyter , MLflow");
        Category stats = category(11L, "Statistiques", "statistiques", data, 1, "Débutant → Avancé");
        Category legacyEmpty = category(12L, "Python", "python", dev, 900, null);
        when(categories.findAllWithDomain()).thenReturn(List.of(ml, stats, legacyEmpty));
        // 4 vidéos + 2 dépôts actifs dans « Machine Learning »
        doAnswer(inv -> {
            RowCallbackHandler h = inv.getArgument(1);
            h.processRow(row(10L, "VIDEO", 4L));
            h.processRow(row(10L, "REPOSITORY", 2L));
            return null;
        }).when(jdbc).query(anyString(), any(RowCallbackHandler.class));

        List<DomainDto> out = service.domains();

        assertEquals(List.of("data-big-data-and-ia", "developpement-logiciel"), out.stream().map(DomainDto::slug).toList());
        DomainDto d = out.get(0);
        assertEquals(List.of("Statistiques", "Machine Learning"), d.subdomains().stream().map(s -> s.name()).toList(),
                "ordre du fichier Excel (position)");
        var mlDto = d.subdomains().get(1);
        assertEquals(6, mlDto.resourceCount());
        assertEquals(4L, mlDto.typeCounts().get("VIDEO"));
        assertEquals(List.of("Python", "R"), mlDto.languages());
        assertEquals(List.of("Jupyter", "MLflow"), mlDto.tools(), "listes nettoyées");
        assertEquals(6, d.resourceCount());
        assertTrue(out.get(1).subdomains().isEmpty(), "ancienne catégorie vide masquée");
    }

    @Test
    void unknownDomainIsNotFound() {
        when(categories.findAllWithDomain()).thenReturn(List.of());
        assertThrows(ApiException.class, () -> service.domain("inexistant"));
        assertEquals("data-big-data-and-ia", service.domain("data-big-data-and-ia").slug());
    }

    @Test
    void careersExposeTechnologiesAndSubdomainSlugs() {
        Career c = new Career();
        c.setName("Data Scientist");
        c.setSlug("data-scientist");
        c.setDomain(data);
        c.setTechnologies("Python, SQL,  scikit-learn ");
        c.setSubdomains("Machine Learning| Statistiques |");
        when(careers.findAllWithDomain()).thenReturn(List.of(c));
        when(categories.findAll()).thenReturn(List.of(
                category(10L, "Machine Learning", "machine-learning", data, 0, null)));

        CareerDto dto = service.careers().get(0);

        assertEquals("data-big-data-and-ia", dto.domainSlug());
        assertEquals(List.of("Python", "SQL", "scikit-learn"), dto.technologies());
        assertEquals(List.of("machine-learning", "statistiques"), dto.subdomains().stream().map(s -> s.slug()).toList(),
                "slug de la catégorie si elle existe, sinon slug calculé");
    }

    @Test
    void guideIsLoadedFromTheCatalogue() {
        Guide g = service.guide();
        assertEquals(4, g.levels().size());
        assertFalse(g.notes().isEmpty());
        assertNotNull(g.levels().get(0).expectations());
    }

    @Test
    void splitIgnoresBlanks() {
        assertEquals(List.of(), TaxonomyService.split(null));
        assertEquals(List.of(), TaxonomyService.split("  "));
        assertEquals(List.of("a", "b"), TaxonomyService.split(" a, ,b ,"));
    }

    private static Domain domain(Long id, String name, String slug, int pos) {
        Domain d = new Domain();
        d.setId(id);
        d.setName(name);
        d.setSlug(slug);
        d.setPosition(pos);
        return d;
    }

    private static Category category(Long id, String name, String slug, Domain d, int pos, String level) {
        Category c = new Category();
        c.setId(id);
        c.setName(name);
        c.setSlug(slug);
        c.setDomain(d);
        c.setPosition(pos);
        c.setLevelHint(level);
        return c;
    }

    private static ResultSet row(long categoryId, String type, long count) throws Exception {
        ResultSet rs = mock(ResultSet.class);
        when(rs.getLong(1)).thenReturn(categoryId);
        when(rs.getString(2)).thenReturn(type);
        when(rs.getLong(3)).thenReturn(count);
        return rs;
    }
}
