package ma.isga.sth.web.admin;

import jakarta.validation.Valid;
import ma.isga.sth.dto.ResourceDtos.ImportReport;
import ma.isga.sth.dto.TaxonomyDtos.*;
import ma.isga.sth.security.CurrentUser;
import ma.isga.sth.service.ConnectorService;
import ma.isga.sth.service.TaxonomyService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Gestion des catégories, technologies et sources ; synchronisation des connecteurs. */
@RestController
@RequestMapping("/api/admin")
public class AdminTaxonomyController {
    private final TaxonomyService taxonomy;
    private final ConnectorService connectors;

    public AdminTaxonomyController(TaxonomyService taxonomy, ConnectorService connectors) {
        this.taxonomy = taxonomy;
        this.connectors = connectors;
    }

    @PostMapping("/categories")
    @ResponseStatus(HttpStatus.CREATED)
    public CategoryDto createCategory(@Valid @RequestBody NamedRequest req) {
        return taxonomy.createCategory(req);
    }

    @PutMapping("/categories/{id}")
    public CategoryDto updateCategory(@PathVariable Long id, @Valid @RequestBody NamedRequest req) {
        return taxonomy.updateCategory(id, req);
    }

    @DeleteMapping("/categories/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteCategory(@PathVariable Long id) {
        taxonomy.deleteCategory(id);
    }

    @GetMapping("/technologies")
    public List<TechnologyDto> technologies() {
        return taxonomy.allTechnologies();
    }

    @PostMapping("/technologies")
    @ResponseStatus(HttpStatus.CREATED)
    public TechnologyDto createTechnology(@Valid @RequestBody NamedRequest req) {
        return taxonomy.createTechnology(req);
    }

    @DeleteMapping("/technologies/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteTechnology(@PathVariable Long id) {
        taxonomy.deleteTechnology(id);
    }

    @GetMapping("/sources")
    public List<SourceDto> sources() {
        return taxonomy.listSources();
    }

    @GetMapping("/sources/connectors")
    public List<String> availableConnectors() {
        return connectors.available();
    }

    @PostMapping("/sources")
    @ResponseStatus(HttpStatus.CREATED)
    public SourceDto createSource(@Valid @RequestBody SourceUpsert req) {
        return taxonomy.upsertSource(null, req);
    }

    @PutMapping("/sources/{id}")
    public SourceDto updateSource(@PathVariable Long id, @Valid @RequestBody SourceUpsert req) {
        return taxonomy.upsertSource(id, req);
    }

    @PostMapping("/sources/{id}/sync")
    public ImportReport sync(@PathVariable Long id, @RequestParam(defaultValue = "false") boolean dryRun) {
        return connectors.sync(id, dryRun, CurrentUser.require().email());
    }
}
