package md.eduincluziv.educationplan.dto;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import md.eduincluziv.educationplan.domain.ObjectiveKind;

public record ObjectiveComponentResponse(UUID id, ObjectiveKind kind, String title, String description,
                                         int displayOrder, LocalDate dueDate, long version,
                                         List<ObjectiveComponentResponse> children) {
    public ObjectiveComponentResponse {
        children = List.copyOf(children);
    }
}
