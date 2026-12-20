package md.eduincluziv.architecture;

final class ArchitectureViolationFactory {
    private ArchitectureViolationFactory() {
    }

    static ArchitectureViolation dependency(
            String ruleId,
            String source,
            String target,
            String description,
            String evidence,
            String sourceModule,
            String targetModule) {
        String owner = targetModule != null && ArchitecturePackages.isBusinessModule(targetModule)
                ? targetModule
                : sourceModule == null ? "shared-architecture" : sourceModule;
        String group = migrationGroup(sourceModule, targetModule, target);
        return ArchitectureViolation.dependency(
                ruleId,
                source,
                target,
                description,
                evidence,
                owner,
                group,
                removalCondition(ruleId, source, sourceModule, targetModule, target));
    }

    static ArchitectureViolation query(
            String source,
            String method,
            String target,
            String description,
            String evidence,
            String sourceModule,
            String targetModule) {
        return ArchitectureViolation.query(
                source,
                method,
                target,
                description,
                evidence,
                targetModule,
                migrationGroup(sourceModule, targetModule, target),
                "Move the query to the table/entity owner or replace it with an owner API that preserves current authorization and transaction semantics.");
    }

    private static String migrationGroup(String sourceModule, String targetModule, String target) {
        if ("md.eduincluziv.security.AuthenticatedUser".equals(target)) {
            return "E-SECURITY-PRINCIPAL-ADAPTER";
        }
        if ("md.eduincluziv.security.SessionRevocationService".equals(target)
                || "md.eduincluziv.security.SessionSummary".equals(target)) {
            return "E-AUTH-SESSION-CONTRACT";
        }
        if (("user".equals(sourceModule) && "audit".equals(targetModule))
                || ("audit".equals(sourceModule) && "user".equals(targetModule))) {
            return "E-AUDIT-USER-CYCLE";
        }
        if (target.contains("StudentSpecialistAssignment")) {
            return "E-ASSIGNMENT-AUTHORIZATION";
        }
        if ("dashboard".equals(sourceModule)) return "E-DASHBOARD";
        if ("report".equals(sourceModule)) return "E-REPORT";
        if ("auth".equals(sourceModule) || "config".equals(sourceModule) || "security".equals(sourceModule)) {
            return "E-AUTH-BOOTSTRAP-SECURITY";
        }
        if ("dossier".equals(sourceModule)) return "E-DOSSIER";
        if ("notification".equals(sourceModule)) return "E-NOTIFICATION";
        if ("document".equals(sourceModule) || "document".equals(targetModule)) return "E-DOCUMENT";
        if ("blog".equals(sourceModule) || "regulation".equals(sourceModule)) return "E-CONTENT-INTEGRATIONS";
        if ("student".equals(targetModule) && SetHolder.ASSIGNMENT_CONSUMERS.contains(sourceModule)) {
            return "E-ASSIGNMENT-AUTHORIZATION";
        }
        if ("user".equals(sourceModule) || "user".equals(targetModule)) return "E-USER-CONTRACTS";
        return "E-" + (sourceModule == null ? "SHARED" : sourceModule.toUpperCase()) + "-BOUNDARIES";
    }

    private static String removalCondition(
            String ruleId,
            String source,
            String sourceModule,
            String targetModule,
            String target) {
        if ("ARCH-05".equals(ruleId) && ("user".equals(sourceModule) || "audit".equals(sourceModule))) {
            return "Remove both static directions in the User/Audit cycle through a common-owned audit write port and User-owned audit authorization/directory APIs; preserve existing transaction semantics.";
        }
        if ("ARCH-09".equals(ruleId)) {
            if ("md.eduincluziv.security.AuthenticatedUser".equals(target)) {
                return "Replace AuthenticatedUser in application and domain APIs with a minimal actor identity contract, adapt it in controllers, preserve role freshness and resource-level authorization, and verify the boundary with security integration tests.";
            }
            if ("md.eduincluziv.security.SessionRevocationService".equals(target)
                    || "md.eduincluziv.security.SessionSummary".equals(target)) {
                return "Expose bounded session listing and revocation through an approved Auth/User application contract while preserving visibility, revocation, role freshness, and suspended-account behavior.";
            }
            return "Move bootstrap and security access behind approved User/Auth application contracts; retain only documented framework wiring that does not touch business persistence internals.";
        }
        if ("ARCH-04".equals(ruleId)
                && "md.eduincluziv.user.event.UserRoleChangedEvent".equals(source)
                && "md.eduincluziv.user.domain.Role".equals(target)) {
            return "Move the role value into the User public contract and migrate the role-change event payload together; preserve after-commit timing and event semantics.";
        }
        if ("ARCH-08".equals(ruleId)) {
            return "Keep third-party integration calls behind the named adapter or port boundary and verify the adapter contract with its existing behavior tests.";
        }
        if ("ARCH-04".equals(ruleId)) {
            return "Replace the direct internal dependency with the target owner's narrow public API or public event contract and preserve caller authorization.";
        }
        if ("ARCH-03".equals(ruleId)) {
            return "Remove the cross-owner entity/query reference after the owner API preserves resource authorization, query scope, and transaction behavior.";
        }
        if ("ARCH-02".equals(ruleId)) {
            return "Replace the cross-owner repository reference with a bounded owner API; preserve existing authorization and transaction behavior.";
        }
        if ("ARCH-01".equals(ruleId)) {
            return "Route the controller through its application service and keep repository access inside the owning module.";
        }
        if ("ARCH-05".equals(ruleId)) {
            return "Remove the exact dependency edge that participates in this module cycle and verify the resulting package graph.";
        }
        if ("ARCH-06".equals(ruleId)) {
            return "Move the presentation dependency out of the domain type and keep request/response adaptation at the controller boundary.";
        }
        if ("ARCH-07".equals(ruleId)) {
            return "Restore the declared controller/application/persistence layer direction without moving business policy into a presentation type.";
        }
        return "Use the approved module contract and keep the integration inside its declared owner boundary.";
    }

    private static final class SetHolder {
        private static final java.util.Set<String> ASSIGNMENT_CONSUMERS = java.util.Set.of(
                "assessment", "session", "appointment", "educationplan");
    }
}
