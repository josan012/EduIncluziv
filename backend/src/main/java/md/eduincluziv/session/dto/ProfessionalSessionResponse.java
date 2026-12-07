package md.eduincluziv.session.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;
import md.eduincluziv.session.domain.ActivityType;
import md.eduincluziv.session.domain.SessionType;

public record ProfessionalSessionResponse(
        UUID id,
        UUID responsibleSpecialistId,
        SessionType sessionType,
        ActivityType activityType,
        LocalDate sessionDate,
        LocalTime startTime,
        int durationMinutes,
        String subject,
        String teacherName,
        String topic,
        String description,
        String professionalObservations,
        List<UUID> participantIds,
        List<SessionParticipantResponse> participants,
        Instant archivedAt,
        Instant createdAt,
        Instant updatedAt,
        long version) {
}
