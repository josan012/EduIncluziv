package md.eduincluziv.session.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;
import md.eduincluziv.session.domain.ActivityType;
import md.eduincluziv.session.domain.SessionType;

public record UpdateProfessionalSessionRequest(
        @NotNull SessionType sessionType,
        @NotNull ActivityType activityType,
        @NotNull @PastOrPresent LocalDate sessionDate,
        @NotNull LocalTime startTime,
        @Positive int durationMinutes,
        @Size(max = 120) String subject,
        @Size(max = 160) String teacherName,
        @NotBlank @Size(max = 300) String topic,
        @NotBlank @Size(max = 50000) String description,
        @Size(max = 50000) String professionalObservations,
        @NotEmpty @Size(max = 100) List<@NotNull UUID> participantIds,
        @NotNull @PositiveOrZero Long version) {
}
