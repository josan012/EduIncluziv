package md.eduincluziv.common.security;

/** Application contract for invalidating all sessions belonging to an account. */
public interface SessionRevoker {
    void revokeAll(String principalName);

    void revokeOthers(String principalName, String currentSessionId);
}
