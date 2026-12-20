package md.eduincluziv.architecture;

record ArchitectureBaselineEntry(
        String id,
        String ruleId,
        String source,
        String target,
        String description,
        String evidence,
        String owningModule,
        String migrationGroup,
        String removalCondition) {

    ArchitectureBaselineEntry {
        if (id.isBlank() || ruleId.isBlank() || source.isBlank() || target.isBlank()
                || description.isBlank() || evidence.isBlank() || owningModule.isBlank()
                || migrationGroup.isBlank() || removalCondition.isBlank()) {
            throw new IllegalArgumentException("Every temporary baseline column must be explicit and nonblank.");
        }
    }

    static ArchitectureBaselineEntry from(ArchitectureViolation violation) {
        return new ArchitectureBaselineEntry(
                violation.id(), violation.ruleId(), violation.source(), violation.target(), violation.description(),
                violation.evidence(), violation.owningModule(), violation.migrationGroup(), violation.removalCondition());
    }
}
