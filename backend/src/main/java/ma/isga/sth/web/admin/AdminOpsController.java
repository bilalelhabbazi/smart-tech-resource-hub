package ma.isga.sth.web.admin;

import ma.isga.sth.domain.IngestionJob;
import ma.isga.sth.domain.Role;
import ma.isga.sth.domain.User;
import ma.isga.sth.dto.AdminDtos.*;
import ma.isga.sth.repo.AuditLogRepository;
import ma.isga.sth.repo.IngestionJobRepository;
import ma.isga.sth.repo.RoleRepository;
import ma.isga.sth.repo.UserRepository;
import ma.isga.sth.security.CurrentUser;
import ma.isga.sth.service.ApiException;
import ma.isga.sth.service.AuditService;
import ma.isga.sth.service.LinkCheckService;
import ma.isga.sth.service.StatsService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/** Tableau de bord, jobs d'ingestion, utilisateurs et journal d'audit. */
@RestController
@RequestMapping("/api/admin")
public class AdminOpsController {
    private final StatsService stats;
    private final IngestionJobRepository jobs;
    private final LinkCheckService linkCheck;
    private final UserRepository users;
    private final RoleRepository roles;
    private final AuditLogRepository auditLogs;
    private final AuditService audit;

    public AdminOpsController(StatsService stats, IngestionJobRepository jobs, LinkCheckService linkCheck,
                              UserRepository users, RoleRepository roles, AuditLogRepository auditLogs, AuditService audit) {
        this.stats = stats;
        this.jobs = jobs;
        this.linkCheck = linkCheck;
        this.users = users;
        this.roles = roles;
        this.auditLogs = auditLogs;
        this.audit = audit;
    }

    @GetMapping("/dashboard")
    public Dashboard dashboard() {
        return stats.dashboard();
    }

    @GetMapping("/ingestion-jobs")
    public Map<String, Object> jobs(@RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "25") int size) {
        Page<IngestionJob> p = jobs.findAllByOrderByStartedAtDesc(PageRequest.of(page, Math.min(size, 100)));
        return Map.of("content", p.getContent().stream().map(AdminOpsController::toDto).toList(),
                "totalElements", p.getTotalElements(), "page", p.getNumber());
    }

    @PostMapping("/link-check")
    public JobDto runLinkCheck(@RequestParam(defaultValue = "50") int batch) {
        return toDto(linkCheck.run(Math.min(batch, 500), CurrentUser.require().email()));
    }

    @GetMapping("/users")
    public Map<String, Object> users(@RequestParam(defaultValue = "") String q, @RequestParam(defaultValue = "0") int page,
                                     @RequestParam(defaultValue = "25") int size) {
        Page<User> p = users.findByEmailContainingIgnoreCaseOrDisplayNameContainingIgnoreCase(q, q, PageRequest.of(page, Math.min(size, 100)));
        return Map.of("content", p.getContent().stream().map(AdminOpsController::toDto).toList(),
                "totalElements", p.getTotalElements(), "page", p.getNumber());
    }

    @PatchMapping("/users/{id}")
    @Transactional
    public AdminUserDto updateUser(@PathVariable Long id, @RequestBody UserUpdate req) {
        User u = users.findById(id).orElseThrow(() -> ApiException.notFound("Utilisateur"));
        if (u.getId().equals(CurrentUser.require().id())) throw ApiException.badRequest("Vous ne pouvez pas modifier votre propre compte ici");
        if (req.role() != null) {
            if (!Role.USER.equals(req.role()) && !Role.ADMIN.equals(req.role())) throw ApiException.badRequest("Rôle invalide");
            u.setRole(roles.findByName(req.role()).orElseThrow());
        }
        if (req.enabled() != null) u.setEnabled(req.enabled());
        audit.log("USER_UPDATE", u.getEmail(), "role=" + req.role() + " enabled=" + req.enabled());
        return toDto(u);
    }

    @GetMapping("/audit")
    public List<AuditDto> audit(@RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "50") int size) {
        return auditLogs.findAllByOrderByCreatedAtDesc(PageRequest.of(page, Math.min(size, 200))).getContent().stream()
                .map(a -> new AuditDto(a.getId(), a.getActor(), a.getAction(), a.getTarget(), a.getDetails(), a.getCreatedAt()))
                .toList();
    }

    static JobDto toDto(IngestionJob j) {
        return new JobDto(j.getId(), j.getSource() != null ? j.getSource().getName() : null, j.getKind().name(),
                j.getStatus().name(), j.isDryRun(), j.getStartedAt(), j.getFinishedAt(), j.getItemsFound(),
                j.getItemsCreated(), j.getItemsUpdated(), j.getItemsDuplicates(), j.getItemsFailed(), j.getLog(),
                j.getTriggeredBy());
    }

    static AdminUserDto toDto(User u) {
        return new AdminUserDto(u.getId(), u.getEmail(), u.getDisplayName(), u.getRole().getName(), u.isEnabled(),
                u.getCreatedAt(), u.getLastLoginAt());
    }
}
