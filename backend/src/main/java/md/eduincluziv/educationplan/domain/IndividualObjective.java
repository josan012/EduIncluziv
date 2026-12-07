package md.eduincluziv.educationplan.domain;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

public record IndividualObjective(UUID id, String title, String description, int displayOrder,
                                 LocalDate dueDate, long version) implements PlanComponent {
    @Override public ObjectiveKind kind() { return ObjectiveKind.INDIVIDUAL; }
    @Override public List<PlanComponent> children() { return List.of(); }
    @Override public void traverse(Consumer<PlanComponent> visitor) { visitor.accept(this); }
}
