package md.eduincluziv.common.audit;

import java.util.UUID;

/** Synchronous write port for recording audit events owned by the Audit module. */
public interface AuditRecorder {

    void record(UUID actorId, String action, String resourceType, UUID resourceId, String outcome);

    void recordSensitiveAccess(UUID actorId, String action, String resourceType, UUID resourceId, String outcome);
}
