package md.eduincluziv.audit.controller;

import java.time.Instant;
import java.util.UUID;
import md.eduincluziv.audit.dto.AuditEventResponse;
import md.eduincluziv.audit.service.AuditQueryService;
import md.eduincluziv.common.security.ActorIdentity;
import org.springframework.data.domain.Page;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/audit-events")
public class AuditController {
    private final AuditQueryService audit;
    public AuditController(AuditQueryService audit) { this.audit = audit; }

    @GetMapping
    public Page<AuditEventResponse> list(@AuthenticationPrincipal ActorIdentity actor,
            @RequestParam(required = false) UUID actorId, @RequestParam(required = false) String action,
            @RequestParam(required = false) String resourceType, @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to, @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "25") int size) {
        return audit.list(actor, actorId, action, resourceType, from, to, page, size);
    }
}
