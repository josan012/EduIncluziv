package md.eduincluziv.audit.service;

import java.time.Instant;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import md.eduincluziv.audit.dto.AuditEventResponse;
import md.eduincluziv.audit.repository.AuditEventRepository;
import md.eduincluziv.common.exception.ApiException;
import md.eduincluziv.common.security.ActorIdentity;
import md.eduincluziv.user.api.UserAccessQuery;
import md.eduincluziv.user.api.UserDirectoryQuery;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuditQueryService {
    private static final int MAX_PAGE_SIZE = 100;
    private final AuditEventRepository events;
    private final UserAccessQuery access;
    private final AuditService audit;
    private final UserDirectoryQuery users;

    public AuditQueryService(AuditEventRepository events, UserAccessQuery access, AuditService audit,
            UserDirectoryQuery users) {
        this.events = events; this.access = access; this.audit = audit; this.users = users;
    }

    @Transactional(readOnly = true)
    public Page<AuditEventResponse> list(ActorIdentity actor, java.util.UUID actorId, String action,
            String resourceType, Instant fromTime, Instant toTime, int page, int size) {
        if (actor == null) throw denied();
        access.requireActiveAdministrator(actor.id());
        if (page < 0 || size < 1 || size > MAX_PAGE_SIZE || (fromTime != null && toTime != null && !fromTime.isBefore(toTime)))
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_AUDIT_QUERY", "Audit filters or pagination are invalid.");
        var auditPage = events.findFiltered(actorId, normalize(action), normalize(resourceType), fromTime,
                toTime, PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "occurredAt").and(Sort.by("id"))));
        Set<UUID> actorIds = auditPage.getContent().stream().map(event -> event.getActorUserId())
                .filter(java.util.Objects::nonNull).collect(Collectors.toSet());
        Map<UUID, String> displayNames = users.displayNamesByIds(actor.id(), actorIds);
        Page<AuditEventResponse> result = auditPage.map(event -> new AuditEventResponse(event.getId(),
                event.getActorUserId(), event.getActorUserId() == null
                        ? null : displayNames.get(event.getActorUserId()), event.getAction(),
                event.getResourceType(), event.getResourceId(), event.getOutcome(), event.getOccurredAt()));
        audit.recordSensitiveAccess(actor.id(), "AUDIT_EVENTS_READ", "AUDIT", null, "SUCCEEDED");
        return result;
    }

    private String normalize(String value) {
        if (value == null || value.isBlank()) return null;
        String normalized = value.trim();
        if (normalized.length() > 80) throw new ApiException(HttpStatus.BAD_REQUEST,
                "INVALID_AUDIT_QUERY", "Audit filters or pagination are invalid.");
        return normalized;
    }

    private ApiException denied() {
        return new ApiException(HttpStatus.FORBIDDEN, "ACCESS_DENIED", "You are not authorized to access this resource.");
    }
}
