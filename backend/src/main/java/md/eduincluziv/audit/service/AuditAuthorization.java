package md.eduincluziv.audit.service;

import java.util.UUID;

/** Active administrator check required before audit-event queries. */
public interface AuditAuthorization {
    void requireActiveAdministrator(UUID actorId);
}
