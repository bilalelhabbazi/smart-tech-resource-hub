package ma.isga.sth.web.admin;

import jakarta.validation.Valid;
import ma.isga.sth.domain.Enums;
import ma.isga.sth.dto.ResourceDtos.*;
import ma.isga.sth.service.ApiException;
import ma.isga.sth.service.ImportService;
import ma.isga.sth.service.ResourceService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;
import java.util.Locale;

/** CRUD des ressources, import CSV/JSON (avec simulation), validation et changement de statut. */
@RestController
@RequestMapping("/api/admin/resources")
public class AdminResourceController {
    private final ResourceService resources;
    private final ImportService importService;

    public AdminResourceController(ResourceService resources, ImportService importService) {
        this.resources = resources;
        this.importService = importService;
    }

    @GetMapping
    public PageResponse<ResourceCard> list(@RequestParam(required = false) String q,
                                           @RequestParam(required = false) Enums.ResourceStatus status,
                                           @RequestParam(required = false) Enums.ResourceType type,
                                           @RequestParam(required = false) String source,
                                           @RequestParam(defaultValue = "0") int page,
                                           @RequestParam(defaultValue = "25") int size) {
        var query = new SearchQuery(q, type, null, null, null, null, null, source, null, "newest");
        return resources.search(query, page, size, null, true, status);
    }

    @GetMapping("/{id}")
    public ResourceDetail get(@PathVariable Long id) {
        return resources.detail(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ResourceDetail create(@Valid @RequestBody ResourceUpsert req) {
        return resources.create(req);
    }

    @PutMapping("/{id}")
    public ResourceDetail update(@PathVariable Long id, @Valid @RequestBody ResourceUpsert req) {
        return resources.update(id, req);
    }

    @PatchMapping("/{id}/status")
    public ResourceDetail status(@PathVariable Long id, @Valid @RequestBody StatusUpdate req) {
        return resources.changeStatus(id, req);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        resources.delete(id);
    }

    /** Import CSV ou JSON. {@code dryRun=true} : rapport de validation sans écriture. */
    @PostMapping(value = "/import", consumes = "multipart/form-data")
    public ImportReport importFile(@RequestParam("file") MultipartFile file,
                                   @RequestParam(defaultValue = "false") boolean dryRun,
                                   @RequestParam(defaultValue = "false") boolean autoApprove) throws IOException {
        String name = file.getOriginalFilename() == null ? "" : file.getOriginalFilename().toLowerCase(Locale.ROOT);
        List<ResourceUpsert> items;
        Enums.JobKind kind;
        if (name.endsWith(".csv")) {
            items = importService.parseCsv(file.getInputStream());
            kind = Enums.JobKind.CSV;
        } else if (name.endsWith(".json")) {
            items = importService.parseJson(file.getInputStream());
            kind = Enums.JobKind.JSON;
        } else {
            throw ApiException.badRequest("Format non supporté (attendu .csv ou .json)");
        }
        if (items.size() > 5000) throw ApiException.badRequest("Fichier trop volumineux (5000 lignes max)");
        return importService.ingest(items, null, kind, dryRun, autoApprove, null);
    }
}
