package md.eduincluziv.educationplan.mapper;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import md.eduincluziv.educationplan.domain.IndividualObjective;
import md.eduincluziv.educationplan.domain.ObjectiveGroup;
import md.eduincluziv.educationplan.domain.ObjectiveKind;
import md.eduincluziv.educationplan.domain.PlanComponent;
import md.eduincluziv.educationplan.dto.ObjectiveComponentResponse;
import md.eduincluziv.educationplan.entity.ObjectiveRecord;
import org.springframework.stereotype.Component;

@Component
public class ObjectiveMapper {

    public List<PlanComponent> toCompositeTree(List<ObjectiveRecord> records) {
        if (records.size() > 500) {
            throw new IllegalStateException("Stored objective hierarchy exceeds the supported size.");
        }
        Map<java.util.UUID, Node> nodes = new HashMap<>();
        for (ObjectiveRecord record : records) {
            nodes.put(record.getId(), new Node(record));
        }
        List<Node> roots = new ArrayList<>();
        for (Node node : nodes.values()) {
            java.util.UUID parentId = node.record.getParentObjectiveId();
            if (parentId == null) {
                roots.add(node);
                continue;
            }
            Node parent = nodes.get(parentId);
            if (parent == null || parent.record.getComponentType() != ObjectiveKind.GROUP) {
                throw new IllegalStateException("Stored objective hierarchy contains an invalid parent.");
            }
            parent.children.add(node);
        }
        roots.sort(Node.ORDER);
        Set<java.util.UUID> visited = new HashSet<>();
        List<PlanComponent> tree = roots.stream().map(root -> toComponent(root, 1, visited)).toList();
        if (visited.size() != records.size()) {
            throw new IllegalStateException("Stored objective hierarchy contains a cycle or unreachable node.");
        }
        return tree;
    }

    public ObjectiveComponentResponse toResponse(PlanComponent component) {
        return new ObjectiveComponentResponse(component.id(), component.kind(), component.title(),
                component.description(), component.displayOrder(), component.dueDate(), component.version(),
                component.children().stream().map(this::toResponse).toList());
    }

    private PlanComponent toComponent(Node node, int depth, Set<java.util.UUID> visited) {
        if (depth > 8 || !visited.add(node.record.getId())) {
            throw new IllegalStateException("Stored objective hierarchy exceeds its depth or contains a cycle.");
        }
        ObjectiveRecord record = node.record;
        if (record.getComponentType() == ObjectiveKind.INDIVIDUAL) {
            if (!node.children.isEmpty()) {
                throw new IllegalStateException("An individual objective cannot have children.");
            }
            return new IndividualObjective(record.getId(), record.getTitle(), record.getDescription(),
                    record.getDisplayOrder(), record.getDueDate(), record.getVersion());
        }
        List<PlanComponent> children = node.children.stream().sorted(Node.ORDER)
                .map(child -> toComponent(child, depth + 1, visited)).toList();
        return new ObjectiveGroup(record.getId(), record.getTitle(), record.getDescription(),
                record.getDisplayOrder(), record.getDueDate(), record.getVersion(), children);
    }

    private static final class Node {
        private static final java.util.Comparator<Node> ORDER = java.util.Comparator
                .comparingInt((Node node) -> node.record.getDisplayOrder()).thenComparing(node -> node.record.getId());
        private final ObjectiveRecord record;
        private final List<Node> children = new ArrayList<>();

        private Node(ObjectiveRecord record) { this.record = record; }
    }
}
