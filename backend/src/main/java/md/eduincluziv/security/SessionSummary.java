package md.eduincluziv.security;

import java.time.Instant;

public record SessionSummary(String sessionReference, Instant createdAt, Instant lastAccessedAt, boolean current) {
}
