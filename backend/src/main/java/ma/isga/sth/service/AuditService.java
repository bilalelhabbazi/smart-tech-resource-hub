package ma.isga.sth.service;

import ma.isga.sth.domain.AuditLog;
import ma.isga.sth.repo.AuditLogRepository;
import ma.isga.sth.security.CurrentUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Journal des actions sensibles de l'administrateur (§12 gouvernance). */
@Service
public class AuditService {
    private final AuditLogRepository repo;

    public AuditService(AuditLogRepository repo) {
        this.repo = repo;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void log(String action, String target, String details) {
        AuditLog a = new AuditLog();
        a.setActor(CurrentUser.get().map(u -> u.email()).orElse("system"));
        a.setAction(action);
        a.setTarget(target);
        a.setDetails(details != null && details.length() > 4000 ? details.substring(0, 4000) : details);
        repo.save(a);
    }
}
