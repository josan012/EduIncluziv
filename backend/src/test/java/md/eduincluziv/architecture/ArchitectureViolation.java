package md.eduincluziv.architecture;

import java.util.Objects;

record ArchitectureViolation(
        String id,
        String ruleId,
        String source,
        String target,
        String description,
        String evidence,
        String owningModule,
        String migrationGroup,
        String removalCondition) {

    ArchitectureViolation {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(ruleId, "ruleId");
        Objects.requireNonNull(source, "source");
        Objects.requireNonNull(target, "target");
        Objects.requireNonNull(description, "description");
        Objects.requireNonNull(evidence, "evidence");
        Objects.requireNonNull(owningModule, "owningModule");
        Objects.requireNonNull(migrationGroup, "migrationGroup");
        Objects.requireNonNull(removalCondition, "removalCondition");
    }

    static ArchitectureViolation dependency(
            String ruleId,
            String source,
            String target,
            String description,
            String evidence,
            String owningModule,
            String migrationGroup,
            String removalCondition) {
        return new ArchitectureViolation(
                ruleId + "|" + source + "->" + target,
                ruleId,
                source,
                target,
                description,
                evidence,
                owningModule,
                migrationGroup,
                removalCondition);
    }

    static ArchitectureViolation query(
            String source,
            String method,
            String target,
            String description,
            String evidence,
            String owningModule,
            String migrationGroup,
            String removalCondition) {
        String id = "ARCH-03|" + source + "#" + method + "->" + target;
        return new ArchitectureViolation(
                id,
                "ARCH-03",
                source,
                target,
                description,
                evidence,
                owningModule,
                migrationGroup,
                removalCondition);
    }
}
