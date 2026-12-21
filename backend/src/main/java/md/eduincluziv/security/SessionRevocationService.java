package md.eduincluziv.security;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Map;
import md.eduincluziv.common.exception.ApiException;
import md.eduincluziv.common.security.SessionRevoker;
import md.eduincluziv.common.security.SessionManagementOperations;
import md.eduincluziv.common.security.SessionSummary;
import org.springframework.http.HttpStatus;
import org.springframework.session.FindByIndexNameSessionRepository;
import org.springframework.session.Session;
import org.springframework.stereotype.Service;

@Service
public class SessionRevocationService implements SessionRevoker, SessionManagementOperations {

    private final FindByIndexNameSessionRepository<? extends Session> sessions;

    public SessionRevocationService(FindByIndexNameSessionRepository<? extends Session> sessions) {
        this.sessions = sessions;
    }

    @Override
    public void revokeAll(String principalName) {
        sessions.findByPrincipalName(principalName).keySet().forEach(sessions::deleteById);
    }

    @Override
    public void revokeOthers(String principalName, String currentSessionId) {
        sessions.findByPrincipalName(principalName).keySet().stream()
                .filter(sessionId -> !sessionId.equals(currentSessionId))
                .forEach(sessions::deleteById);
    }

    @Override
    public java.util.List<SessionSummary> list(String principalName, String currentSessionId) {
        Map<String, ? extends Session> ownedSessions = sessions.findByPrincipalName(principalName);
        return ownedSessions.values().stream()
                .map(session -> new SessionSummary(fingerprint(session.getId()), session.getCreationTime(),
                        session.getLastAccessedTime(), session.getId().equals(currentSessionId)))
                .sorted(java.util.Comparator.comparing(SessionSummary::createdAt).reversed())
                .toList();
    }

    @Override
    public boolean revoke(String principalName, String sessionReference, String currentSessionId) {
        Map<String, ? extends Session> ownedSessions = sessions.findByPrincipalName(principalName);
        String sessionId = ownedSessions.values().stream()
                .filter(session -> MessageDigest.isEqual(
                        fingerprint(session.getId()).getBytes(StandardCharsets.US_ASCII),
                        sessionReference.getBytes(StandardCharsets.US_ASCII)))
                .map(Session::getId)
                .findFirst()
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "SESSION_NOT_FOUND", "The requested session was not found."));
        sessions.deleteById(sessionId);
        return sessionId.equals(currentSessionId);
    }

    private String fingerprint(String sessionId) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(sessionId.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable.", exception);
        }
    }
}
