package md.eduincluziv.common.security;

import java.time.Instant;

/** Credential-free view of a session owned by the authenticated principal. */
public record SessionSummary(String sessionReference, Instant createdAt, Instant lastAccessedAt, boolean current) {
}
