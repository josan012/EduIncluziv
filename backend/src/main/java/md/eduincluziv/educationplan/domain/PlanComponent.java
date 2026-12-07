package md.eduincluziv.educationplan.domain;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

/** Common Composite contract used by objective leaves and groups. */
public sealed interface PlanComponent permits IndividualObjective, ObjectiveGroup {
    UUID id();
    String title();
    String description();
    int displayOrder();
    LocalDate dueDate();
    long version();
    ObjectiveKind kind();
    List<PlanComponent> children();
    void traverse(Consumer<PlanComponent> visitor);
}
