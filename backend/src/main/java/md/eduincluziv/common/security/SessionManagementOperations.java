package md.eduincluziv.common.security;

import java.util.List;

/** Narrow port for listing and revoking a caller's authenticated sessions. */
public interface SessionManagementOperations {
    List<SessionSummary> list(String principalName, String currentSessionId);

    boolean revoke(String principalName, String sessionReference, String currentSessionId);
}
