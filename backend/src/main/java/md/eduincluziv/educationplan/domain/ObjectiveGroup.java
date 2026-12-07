package md.eduincluziv.educationplan.domain;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

public record ObjectiveGroup(UUID id, String title, String description, int displayOrder,
                             LocalDate dueDate, long version, List<PlanComponent> children)
        implements PlanComponent {
    public ObjectiveGroup {
        children = List.copyOf(children);
    }

    @Override public ObjectiveKind kind() { return ObjectiveKind.GROUP; }

    @Override
    public void traverse(Consumer<PlanComponent> visitor) {
        visitor.accept(this);
        children.forEach(child -> child.traverse(visitor));
    }
}
