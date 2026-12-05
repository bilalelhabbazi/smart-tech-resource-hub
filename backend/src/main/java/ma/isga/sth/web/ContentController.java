package ma.isga.sth.web;

import ma.isga.sth.dto.ContentDtos.ReaderPage;
import ma.isga.sth.dto.ContentDtos.RepoContent;
import ma.isga.sth.dto.ContentDtos.RepoView;
import ma.isga.sth.service.GitHubRepoService;
import ma.isga.sth.service.ReaderService;
import org.springframework.web.bind.annotation.*;

/** Contenu consultable dans la plateforme : lecteur de documentation et explorateur de dépôts. */
@RestController
@RequestMapping("/api/resources/{id}")
public class ContentController {
    private final ReaderService reader;
    private final GitHubRepoService repos;

    public ContentController(ReaderService reader, GitHubRepoService repos) {
        this.reader = reader;
        this.repos = repos;
    }

    @GetMapping("/read")
    public ReaderPage read(@PathVariable Long id, @RequestParam(required = false) String url) {
        return reader.read(id, url);
    }

    @GetMapping("/repo")
    public RepoView repo(@PathVariable Long id) {
        return repos.view(id);
    }

    @GetMapping("/repo/contents")
    public RepoContent contents(@PathVariable Long id, @RequestParam(defaultValue = "") String path) {
        return repos.contents(id, path);
    }
}
