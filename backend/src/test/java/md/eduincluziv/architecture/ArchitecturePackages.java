package md.eduincluziv.architecture;

import com.tngtech.archunit.core.domain.JavaClass;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class ArchitecturePackages {
    static final String ROOT = "md.eduincluziv";

    static final List<String> BUSINESS_MODULES = List.of(
            "auth", "user", "student", "assessment", "session", "appointment", "educationplan",
            "document", "report", "blog", "regulation", "notification", "audit", "dashboard", "dossier");

    static final Set<String> SUPPORT_PACKAGES = Set.of("common", "config", "security");
    static final Set<String> ARCHITECTURE_NODES = Set.of(
            "auth", "user", "student", "assessment", "session", "appointment", "educationplan", "document",
            "report", "blog", "regulation", "notification", "audit", "dashboard", "dossier", "common",
            "config", "security");

    static final Map<String, Set<String>> ALLOWED_PUBLIC_API_DEPENDENCIES = Map.ofEntries(
            Map.entry("auth", Set.of("user")),
            Map.entry("user", Set.of()),
            Map.entry("student", Set.of("user")),
            Map.entry("assessment", Set.of("student")),
            Map.entry("session", Set.of("student", "user")),
            Map.entry("appointment", Set.of("student")),
            Map.entry("educationplan", Set.of("student")),
            Map.entry("document", Set.of("student")),
            Map.entry("report", Set.of("assessment", "session", "student", "document", "user")),
            Map.entry("blog", Set.of("user", "document")),
            Map.entry("regulation", Set.of("user", "document")),
            Map.entry("notification", Set.of("user", "report")),
            Map.entry("audit", Set.of("user")),
            Map.entry("dashboard", Set.of("appointment", "student", "user")),
            Map.entry("dossier", Set.of("assessment", "document", "educationplan", "session", "student")));

    static final Map<String, Set<String>> ALLOWED_SUPPORT_API_TYPES = Map.of(
            "config", Set.of(
                    "md.eduincluziv.user.api.AccountAuthenticationOperations",
                    "md.eduincluziv.user.api.AccountStatus",
                    "md.eduincluziv.user.api.AdministratorBootstrapOperations",
                    "md.eduincluziv.user.api.UserResponse"),
            "security", Set.of(
                    "md.eduincluziv.user.api.AccountAuthenticationOperations",
                    "md.eduincluziv.user.api.Role",
                    "md.eduincluziv.user.api.UserResponse"));

    static final Set<String> PUBLIC_EVENT_TYPES = Set.of(
            "md.eduincluziv.user.event.UserRoleChangedEvent",
            "md.eduincluziv.user.event.UserSuspendedEvent",
            "md.eduincluziv.user.event.UserReactivatedEvent",
            "md.eduincluziv.report.event.ReportGeneratedEvent");

    static final Set<String> APPROVED_SHARED_CONTRACT_TYPES = Set.of(
            "md.eduincluziv.common.audit.AuditRecorder",
            "md.eduincluziv.common.email.EmailGateway",
            "md.eduincluziv.common.event.AfterCommitEventPublisher",
            "md.eduincluziv.common.event.DomainEvent",
            "md.eduincluziv.common.exception.ApiException",
            "md.eduincluziv.common.security.ActorIdentity",
            "md.eduincluziv.common.security.SessionManagementOperations",
            "md.eduincluziv.common.security.SessionSummary",
            "md.eduincluziv.common.security.SessionRevoker");

    private ArchitecturePackages() {
    }

    static String moduleOf(JavaClass javaClass) {
        return moduleOf(javaClass.getPackageName());
    }

    static String moduleOf(String packageOrClassName) {
        if (!packageOrClassName.startsWith(ROOT + ".")) {
            return null;
        }
        String remainder = packageOrClassName.substring(ROOT.length() + 1);
        int separator = remainder.indexOf('.');
        String firstSegment = separator < 0 ? remainder : remainder.substring(0, separator);
        return ARCHITECTURE_NODES.contains(firstSegment) ? firstSegment : null;
    }

    static boolean isBusinessModule(String module) {
        return module != null && BUSINESS_MODULES.contains(module);
    }

    static boolean isPublicContract(String packageName, String ownerModule) {
        String publicRoot = ROOT + "." + ownerModule + ".api";
        return packageName.equals(publicRoot) || packageName.startsWith(publicRoot + ".");
    }

    static boolean isPublicEvent(String className, String packageName, String ownerModule) {
        return PUBLIC_EVENT_TYPES.contains(className)
                && packageName.equals(ROOT + "." + ownerModule + ".event");
    }

    static boolean allowsPublicDependency(String consumer, String owner) {
        return ALLOWED_PUBLIC_API_DEPENDENCIES.getOrDefault(consumer, Set.of()).contains(owner);
    }

    static boolean allowsSupportApiDependency(String consumer, String targetType) {
        return ALLOWED_SUPPORT_API_TYPES.getOrDefault(consumer, Set.of()).contains(targetType);
    }

    static boolean isBusinessPackage(String packageName) {
        String module = moduleOf(packageName);
        return isBusinessModule(module);
    }

    static boolean isUnder(String packageName, String module, String layer) {
        return packageName.equals(ROOT + "." + module + "." + layer)
                || packageName.startsWith(ROOT + "." + module + "." + layer + ".");
    }

    static String evidencePath(String sourceClass) {
        return "backend/src/main/java/" + sourceClass.replace('.', '/') + ".java";
    }
}
