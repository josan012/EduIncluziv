package md.eduincluziv.session.dto;

import java.util.UUID;

public record SessionParticipantResponse(
        UUID id,
        String firstName,
        String lastName,
        String registrationCode) {
}
