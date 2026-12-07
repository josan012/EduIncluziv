package md.eduincluziv.audit.service;

import java.time.Clock;
import java.util.UUID;
import md.eduincluziv.audit.entity.AuditEvent;
import md.eduincluziv.audit.repository.AuditEventRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuditService {

    private final AuditEventRepository repository;
    private final Clock clock;

    public AuditService(AuditEventRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    public void record(UUID actorId, String action, String resourceType, UUID resourceId, String outcome) {
        repository.save(new AuditEvent(actorId, action, resourceType,
                resourceId == null ? null : resourceId.toString(), outcome, clock.instant()));
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordSensitiveAccess(UUID actorId, String action, String resourceType, UUID resourceId,
                                      String outcome) {
        record(actorId, action, resourceType, resourceId, outcome);
    }
}
