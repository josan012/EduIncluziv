package md.eduincluziv.student.dto;

import jakarta.validation.constraints.NotNull;
import java.util.UUID;

public record StudentAssignmentRequest(@NotNull UUID specialistUserId) {
}
