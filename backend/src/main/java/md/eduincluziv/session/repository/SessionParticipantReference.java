package md.eduincluziv.session.repository;

import java.util.UUID;

public record SessionParticipantReference(
        UUID sessionId,
        UUID studentId) {
}
