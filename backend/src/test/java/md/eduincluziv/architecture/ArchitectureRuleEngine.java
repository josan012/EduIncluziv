package md.eduincluziv.architecture;

import com.tngtech.archunit.core.domain.Dependency;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import jakarta.persistence.Embeddable;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityManager;
import jakarta.persistence.MappedSuperclass;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.data.repository.Repository;
import org.springframework.jdbc.core.JdbcOperations;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.RestController;

final class ArchitectureRuleEngine {
    private static final Set<String> APPROVED_INTEGRATION_BOUNDARIES = Set.of(
            "md.eduincluziv.document.infrastructure.LocalFileStorageAdapter",
            "md.eduincluziv.notification.SpringMailEmailGateway",
            "md.eduincluziv.report.render.PdfBoxRendererAdapter",
            "md.eduincluziv.report.render.PdfDecorationSupport",
            "md.eduincluziv.report.render.PageNumberDecorator",
            "md.eduincluziv.auth.service.MfaSecretCipher",
            "md.eduincluziv.auth.service.TotpService",
            "md.eduincluziv.blog.domain.BlogContentSanitizer");

    private ArchitectureRuleEngine() {
    }

    static List<ArchitectureViolation> analyze(JavaClasses classes, Path productionSources) throws java.io.IOException {
        Map<String, JavaClass> classByName = new HashMap<>();
        for (JavaClass javaClass : classes) classByName.put(javaClass.getName(), javaClass);
        List<DependencyEdge> edges = dependencies(classes);
        List<ArchitectureViolation> violations = new ArrayList<>();

        addControllerRepositoryViolations(edges, violations);
        addCrossOwnerRepositoryViolations(edges, violations);
        addCrossOwnerEntityViolations(edges, violations);
        addModuleContractViolations(edges, violations);
        addModuleCycleViolations(edges, violations);
        addDomainPresentationViolations(edges, violations);
        addLayerDirectionViolations(edges, violations);
        addExternalIntegrationViolations(edges, violations);
        addSharedPackageViolations(edges, violations);
        violations.addAll(PublicApiBoundaryScanner.scan(classes));
        QueryOwnershipScanner.QueryOwnershipResult queryResult = QueryOwnershipScanner.scan(productionSources, classes);
        violations.addAll(queryResult.violations());

        addAdapterPortViolations(classByName, violations);
        return distinctAndSorted(violations);
    }

    static List<ArchitectureViolation> analyzeDependencies(JavaClasses classes) {
        List<DependencyEdge> edges = dependencies(classes);
        List<ArchitectureViolation> violations = new ArrayList<>();
        addControllerRepositoryViolations(edges, violations);
        addCrossOwnerRepositoryViolations(edges, violations);
        addCrossOwnerEntityViolations(edges, violations);
        addModuleContractViolations(edges, violations);
        addModuleCycleViolations(edges, violations);
        addDomainPresentationViolations(edges, violations);
        addLayerDirectionViolations(edges, violations);
        addExternalIntegrationViolations(edges, violations);
        addSharedPackageViolations(edges, violations);
        violations.addAll(PublicApiBoundaryScanner.scan(classes));
        return distinctAndSorted(violations);
    }

    private static void addControllerRepositoryViolations(
            List<DependencyEdge> edges,
            List<ArchitectureViolation> violations) {
        for (DependencyEdge edge : edges) {
            if (isUnderLayer(edge.sourcePackage(), "controller") && isPersistenceInfrastructure(edge.targetClass())) {
                violations.add(edge.violation("ARCH-01", "Controller directly depends on repository or persistence infrastructure"));
            }
        }
    }

    private static void addCrossOwnerRepositoryViolations(
            List<DependencyEdge> edges,
            List<ArchitectureViolation> violations) {
        for (DependencyEdge edge : edges) {
            if (isCrossBusinessDependency(edge) && isRepository(edge.targetClass())) {
                violations.add(edge.violation("ARCH-02", "Business module depends on another module's repository"));
            }
        }
    }

    private static void addCrossOwnerEntityViolations(
            List<DependencyEdge> edges,
            List<ArchitectureViolation> violations) {
        for (DependencyEdge edge : edges) {
            if (isCrossBusinessDependency(edge) && isJpaMapped(edge.targetClass())) {
                violations.add(edge.violation("ARCH-03", "Business module depends on another module's persistence entity"));
            }
        }
    }

    private static void addModuleContractViolations(
            List<DependencyEdge> edges,
            List<ArchitectureViolation> violations) {
        for (DependencyEdge edge : edges) {
            if (isCrossBusinessDependency(edge)
                    && (!ArchitecturePackages.isPublicContract(edge.targetPackage(), edge.targetModule())
                    && !ArchitecturePackages.isPublicEvent(
                    edge.targetName(), edge.targetPackage(), edge.targetModule())
                    || !ArchitecturePackages.allowsPublicDependency(edge.sourceModule(), edge.targetModule()))) {
                violations.add(edge.violation(
                        "ARCH-04",
                        "Cross-module dependency targets an internal package instead of an owner API or public event contract"));
            }
        }
    }

    private static void addModuleCycleViolations(
            List<DependencyEdge> edges,
            List<ArchitectureViolation> violations) {
        Map<String, Set<String>> graph = new LinkedHashMap<>();
        for (String node : ArchitecturePackages.ARCHITECTURE_NODES) graph.put(node, new LinkedHashSet<>());
        for (DependencyEdge edge : edges) {
            if (isArchitectureEdge(edge)) graph.get(edge.sourceModule()).add(edge.targetModule());
        }
        Map<String, Set<String>> reachability = transitiveClosure(graph);
        for (DependencyEdge edge : edges) {
            if (isArchitectureEdge(edge)
                    && reachability.getOrDefault(edge.targetModule(), Set.of()).contains(edge.sourceModule())) {
                violations.add(edge.violation(
                        "ARCH-05",
                        "Static Java dependency participates in a cycle between business or support packages"));
            }
        }
    }

    private static void addDomainPresentationViolations(
            List<DependencyEdge> edges,
            List<ArchitectureViolation> violations) {
        for (DependencyEdge edge : edges) {
            if (isUnderLayer(edge.sourcePackage(), "domain") && isPresentationType(edge.targetPackage())) {
                violations.add(edge.violation("ARCH-06", "Domain type depends on a presentation component"));
            }
        }
    }

    private static void addLayerDirectionViolations(
            List<DependencyEdge> edges,
            List<ArchitectureViolation> violations) {
        for (DependencyEdge edge : edges) {
            if (isUnderLayer(edge.sourcePackage(), "domain")
                    && isUnderLayer(edge.targetPackage(), "dto")) {
                violations.add(edge.violation("ARCH-07", "Domain type depends on a web or transport DTO"));
            }
            if (isUnderLayer(edge.sourcePackage(), "domain")
                    && (isUnderLayer(edge.targetPackage(), "repository")
                    || isUnderLayer(edge.targetPackage(), "entity")
                    || isUnderLayer(edge.targetPackage(), "infrastructure"))) {
                violations.add(edge.violation("ARCH-07", "Domain type depends on persistence or infrastructure implementation"));
            }
            if (edge.sourceModule() != null
                    && edge.sourceModule().equals(edge.targetModule())
                    && isBusinessImplementationLayer(edge.sourcePackage())
                    && isUnderLayer(edge.targetPackage(), "controller")) {
                violations.add(edge.violation("ARCH-07", "Business implementation depends on a presentation controller"));
            }
        }

        Map<String, List<DependencyEdge>> controllerEdges = edges.stream()
                .filter(edge -> isUnderLayer(edge.sourcePackage(), "controller") && isControllerClass(edge.sourceClass()))
                .collect(java.util.stream.Collectors.groupingBy(DependencyEdge::source));
        for (Map.Entry<String, List<DependencyEdge>> entry : controllerEdges.entrySet()) {
            String module = ArchitecturePackages.moduleOf(entry.getValue().getFirst().sourcePackage());
            boolean delegatesToApplication = entry.getValue().stream().anyMatch(edge ->
                    edge.sourceModule().equals(module)
                            && (isUnderLayer(edge.targetPackage(), "service")
                            || isUnderLayer(edge.targetPackage(), "facade")));
            if (!delegatesToApplication) {
                DependencyEdge edge = entry.getValue().getFirst();
                violations.add(ArchitectureViolationFactory.dependency(
                        "ARCH-07",
                        edge.source(),
                        "<missing-application-service-or-facade>",
                        "Controller has no direct application-service or Facade dependency",
                        edge.evidence(),
                        edge.sourceModule(),
                        edge.sourceModule()));
            }
        }
    }

    private static void addExternalIntegrationViolations(
            List<DependencyEdge> edges,
            List<ArchitectureViolation> violations) {
        for (DependencyEdge edge : edges) {
            if (isExternalIntegration(edge.targetName())
                    && !isApprovedIntegrationBoundary(edge.source())) {
                violations.add(edge.violation(
                        "ARCH-08",
                        "Third-party file, mail, PDF, sanitization, or one-time-password integration is outside its named adapter boundary"));
            }
        }
    }

    private static void addSharedPackageViolations(
            List<DependencyEdge> edges,
            List<ArchitectureViolation> violations) {
        for (DependencyEdge edge : edges) {
            if ("common".equals(edge.sourceModule()) && ArchitecturePackages.isBusinessModule(edge.targetModule())) {
                violations.add(edge.violation(
                        "ARCH-09",
                        "Shared common package depends on a business module"));
                continue;
            }
            if ("common".equals(edge.targetModule())
                    && (ArchitecturePackages.isBusinessModule(edge.sourceModule())
                    || "config".equals(edge.sourceModule())
                    || "security".equals(edge.sourceModule()))
                    && !ArchitecturePackages.APPROVED_SHARED_CONTRACT_TYPES.contains(edge.targetName())) {
                violations.add(edge.violation(
                        "ARCH-09",
                        "Dependency targets an unapproved shared common type"));
            }
            if (("config".equals(edge.sourceModule()) || "security".equals(edge.sourceModule()))
                    && ArchitecturePackages.isBusinessModule(edge.targetModule())
                    && !(ArchitecturePackages.isPublicContract(edge.targetPackage(), edge.targetModule())
                    && ArchitecturePackages.allowsSupportApiDependency(edge.sourceModule(), edge.targetModule()))
                    && !isApprovedBootstrapException(edge.source(), edge.targetName())) {
                violations.add(edge.violation(
                        "ARCH-09",
                        "Config or security support depends on a business module internal type"));
            }
            if (ArchitecturePackages.isBusinessModule(edge.sourceModule())
                    && "security".equals(edge.targetModule())
                    && !("md.eduincluziv.security.AuthenticatedUser".equals(edge.targetName())
                    && isUnderLayer(edge.sourcePackage(), "controller")
                    && isControllerClass(edge.sourceClass()))) {
                violations.add(edge.violation(
                        "ARCH-09",
                        "Business module depends on security support internals outside its controller principal adapter"));
            }
        }
    }

    private static boolean isApprovedBootstrapException(String source, String target) {
        return source.equals("md.eduincluziv.config.OpenApiConfiguration")
                && target.equals("md.eduincluziv.auth.controller.AuthController");
    }

    private static boolean isApprovedIntegrationBoundary(String source) {
        return APPROVED_INTEGRATION_BOUNDARIES.stream()
                .anyMatch(approved -> source.equals(approved) || source.startsWith(approved + "$"));
    }

    private static boolean isControllerClass(JavaClass source) {
        return source.isAnnotatedWith(RestController.class) || source.isAnnotatedWith(Controller.class);
    }

    private static boolean isBusinessImplementationLayer(String packageName) {
        return List.of("service", "facade", "domain", "repository", "entity", "infrastructure", "validator",
                        "mapper", "factory", "generator", "render", "access", "command")
                .stream().anyMatch(layer -> isUnderLayer(packageName, layer));
    }

    private static void addAdapterPortViolations(
            Map<String, JavaClass> classByName,
            List<ArchitectureViolation> violations) {
        verifyAdapterPort(classByName,
                "md.eduincluziv.document.infrastructure.DocumentStorage",
                "md.eduincluziv.document.infrastructure.LocalFileStorageAdapter", violations);
        verifyAdapterPort(classByName,
                "md.eduincluziv.notification.EmailGateway",
                "md.eduincluziv.notification.SpringMailEmailGateway", violations);
        verifyAdapterPort(classByName,
                "md.eduincluziv.report.render.PdfRenderer",
                "md.eduincluziv.report.render.PdfBoxRendererAdapter", violations);
    }

    private static void verifyAdapterPort(
            Map<String, JavaClass> classByName,
            String portName,
            String adapterName,
            List<ArchitectureViolation> violations) {
        JavaClass port = classByName.get(portName);
        JavaClass adapter = classByName.get(adapterName);
        if (port == null || adapter == null) return;
        boolean valid = port.isInterface() && adapter.getAllRawInterfaces().stream()
                .anyMatch(rawInterface -> rawInterface.getName().equals(portName));
        if (!valid) {
            String owner = ArchitecturePackages.moduleOf(adapter);
            violations.add(ArchitectureViolationFactory.dependency(
                    "ARCH-08",
                    adapterName,
                    portName,
                    "Named infrastructure adapter does not implement its declared application port",
                    "Adapter and port declarations are present in production classes but are not connected by an interface implementation",
                    owner,
                    owner));
        }
    }

    private static List<DependencyEdge> dependencies(JavaClasses classes) {
        Map<String, DependencyEdge> distinct = new LinkedHashMap<>();
        for (JavaClass javaClass : classes) {
            if (javaClass.getName().matches(".*\\$\\d+(?:\\$.*)?")) continue;
            for (Dependency dependency : javaClass.getDirectDependenciesFromSelf()) {
                JavaClass origin = dependency.getOriginClass();
                JavaClass target = dependency.getTargetClass();
                String sourceModule = ArchitecturePackages.moduleOf(origin);
                String targetModule = ArchitecturePackages.moduleOf(target);
                String key = origin.getName() + "->" + target.getName();
                distinct.putIfAbsent(key, new DependencyEdge(
                        origin.getName(), origin.getPackageName(), sourceModule,
                        target.getName(), target.getPackageName(), targetModule,
                        dependency.getDescription() + " (line " + dependency.getSourceCodeLocation().getLineNumber() + ")",
                        origin, target));
            }
        }
        return List.copyOf(distinct.values());
    }

    private static boolean isCrossBusinessDependency(DependencyEdge edge) {
        return ArchitecturePackages.isBusinessModule(edge.sourceModule())
                && ArchitecturePackages.isBusinessModule(edge.targetModule())
                && !edge.sourceModule().equals(edge.targetModule());
    }

    private static boolean isArchitectureEdge(DependencyEdge edge) {
        return edge.sourceModule() != null && edge.targetModule() != null
                && !edge.sourceModule().equals(edge.targetModule());
    }

    private static boolean isUnderLayer(String packageName, String layer) {
        return packageName.contains("." + layer + ".")
                || packageName.endsWith("." + layer);
    }

    private static boolean isPersistenceInfrastructure(JavaClass target) {
        String name = target.getName();
        return isRepository(target)
                || isJpaMapped(target)
                || EntityManager.class.getName().equals(name)
                || "org.springframework.jdbc.core.JdbcTemplate".equals(name)
                || JdbcOperations.class.getName().equals(name);
    }

    private static boolean isRepository(JavaClass target) {
        return isUnderLayer(target.getPackageName(), "repository")
                || target.isAnnotatedWith(org.springframework.stereotype.Repository.class)
                || target.isAssignableTo(Repository.class);
    }

    private static boolean isJpaMapped(JavaClass target) {
        return target.isAnnotatedWith(Entity.class)
                || target.isAnnotatedWith(Embeddable.class)
                || target.isAnnotatedWith(MappedSuperclass.class);
    }

    private static boolean isPresentationType(String packageName) {
        return isPackageLayer(packageName, "controller")
                || isPackageLayer(packageName, "dto")
                || packageName.startsWith("org.springframework.web.")
                || packageName.startsWith("org.springframework.http.")
                || packageName.startsWith("jakarta.servlet.")
                || packageName.startsWith("org.springdoc.");
    }

    private static boolean isPackageLayer(String packageName, String layer) {
        return packageName.contains("." + layer + ".") || packageName.endsWith("." + layer);
    }

    private static boolean isExternalIntegration(String target) {
        return target.startsWith("org.apache.pdfbox.")
                || target.startsWith("org.springframework.mail.")
                || target.startsWith("jakarta.mail.")
                || target.startsWith("java.nio.file.")
                || target.startsWith("org.jsoup.")
                || target.startsWith("com.eatthepath.otp.")
                || target.startsWith("org.apache.commons.codec.");
    }

    private static Map<String, Set<String>> transitiveClosure(Map<String, Set<String>> graph) {
        Map<String, Set<String>> reachable = new LinkedHashMap<>();
        for (String node : graph.keySet()) reachable.put(node, new HashSet<>(graph.get(node)));
        for (String middle : graph.keySet()) {
            for (String source : graph.keySet()) {
                if (reachable.get(source).contains(middle)) {
                    reachable.get(source).addAll(reachable.get(middle));
                }
            }
        }
        return reachable;
    }

    private static List<ArchitectureViolation> distinctAndSorted(Collection<ArchitectureViolation> violations) {
        Map<String, ArchitectureViolation> distinct = new LinkedHashMap<>();
        for (ArchitectureViolation violation : violations) distinct.putIfAbsent(violation.id(), violation);
        return distinct.values().stream().sorted(Comparator.comparing(ArchitectureViolation::ruleId)
                .thenComparing(ArchitectureViolation::id)).toList();
    }

    private record DependencyEdge(
            String source,
            String sourcePackage,
            String sourceModule,
            String targetName,
            String targetPackage,
            String targetModule,
            String evidence,
            JavaClass sourceClass,
            JavaClass targetClass) {

        ArchitectureViolation violation(String ruleId, String description) {
            String owner = targetModule != null && ArchitecturePackages.isBusinessModule(targetModule)
                    ? targetModule
                    : sourceModule;
            return ArchitectureViolationFactory.dependency(
                    ruleId, source, targetName, description, evidence, sourceModule, owner);
        }
    }
}
