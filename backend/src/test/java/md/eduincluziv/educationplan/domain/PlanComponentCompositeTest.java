package md.eduincluziv.educationplan.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PlanComponentCompositeTest {
    @Test
    void traversesNestedGroupsAndIndividualLeavesThroughCommonComponent() {
        IndividualObjective leaf = new IndividualObjective(UUID.randomUUID(), "Read ten words", "", 1, null, 0);
        ObjectiveGroup nested = new ObjectiveGroup(UUID.randomUUID(), "Vocabulary", "", 1, null, 0, List.of(leaf));
        ObjectiveGroup root = new ObjectiveGroup(UUID.randomUUID(), "Communication", "", 1, null, 0, List.of(nested));
        List<PlanComponent> visited = new ArrayList<>();

        root.traverse(visited::add);

        assertThat(visited).containsExactly(root, nested, leaf);
        assertThat(leaf.children()).isEmpty();
        assertThat(visited.stream().filter(component -> component.kind() == ObjectiveKind.INDIVIDUAL))
                .containsExactly(leaf);
    }
}
