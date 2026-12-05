package ma.isga.sth.web;

import ma.isga.sth.dto.TaxonomyDtos.*;
import org.springframework.web.bind.annotation.PathVariable;

import java.util.List;
import ma.isga.sth.service.TaxonomyService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/taxonomy")
public class TaxonomyController {
    private final TaxonomyService taxonomy;

    public TaxonomyController(TaxonomyService taxonomy) {
        this.taxonomy = taxonomy;
    }

    @GetMapping
    public Taxonomy all() {
        return taxonomy.taxonomy();
    }

    /** Domaines → sous-domaines (catalogue Excel), avec compteurs de ressources. */
    @GetMapping("/domains")
    public List<DomainDto> domains() {
        return taxonomy.domains();
    }

    @GetMapping("/domains/{slug}")
    public DomainDto domain(@PathVariable String slug) {
        return taxonomy.domain(slug);
    }

    /** Métiers (mission, compétences, sous-domaines recommandés). */
    @GetMapping("/careers")
    public List<CareerDto> careers() {
        return taxonomy.careers();
    }

    /** Niveaux (attentes, livrables, progression) et notes de lecture du catalogue. */
    @GetMapping("/guide")
    public Guide guide() {
        return taxonomy.guide();
    }
}
