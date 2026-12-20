package md.eduincluziv.architecture;

import static org.assertj.core.api.Assertions.assertThat;

import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ArchitectureBoundaryTest {
    private static final Path PRODUCTION_CLASSES = Path.of("target/classes");
    private static final Path PRODUCTION_SOURCES = Path.of("src/main/java");

    @Test
    void productionPackagesAreImportedAndTheArchitectureRatchetIsCurrent() throws IOException {
        JavaClasses imported = importProductionClasses();
        List<JavaClass> productionClasses = asList(imported);
        assertThat(productionClasses).hasSizeGreaterThan(200);

        Set<String> modules = productionClasses.stream()
                .map(ArchitecturePackages::moduleOf)
                .filter(java.util.Objects::nonNull)
                .collect(java.util.stream.Collectors.toSet());
        assertThat(modules).containsAll(ArchitecturePackages.BUSINESS_MODULES)
                .containsAll(ArchitecturePackages.SUPPORT_PACKAGES);

        QueryOwnershipScanner.QueryOwnershipResult queryScan =
                QueryOwnershipScanner.scan(PRODUCTION_SOURCES, imported);
        assertThat(queryScan.unsupportedQueries())
                .as("Static source scan must report any query form it cannot inspect")
                .isEmpty();

        List<ArchitectureViolation> violations = ArchitectureRuleEngine.analyze(imported, PRODUCTION_SOURCES);
        List<ArchitectureBaselineEntry> baseline = ArchitectureBaseline.load();
        ArchitectureRatchet.Result result = ArchitectureRatchet.compare(violations, baseline);
        printRuleSummary(productionClasses.size(), result, queryScan.violations().size());
        if (!result.passed()) {
            result.current().forEach(ArchitectureBoundaryTest::printViolationEvidence);
        }
        assertThat(result.passed()).as(result.diagnostic()).isTrue();
    }

    @Test
    void knownGoFParticipantsRemainInsideTheInspectedProductionSet() throws IOException {
        Set<String> importedNames = new java.util.HashSet<>();
        importProductionClasses().forEach(javaClass -> importedNames.add(javaClass.getName()));

        assertThat(importedNames).contains(
                "md.eduincluziv.report.domain.ReportOutputCatalog",
                "md.eduincluziv.report.factory.ReportCreator",
                "md.eduincluziv.report.factory.SpecialistModuleFactory",
                "md.eduincluziv.report.domain.ReportDataBuilder",
                "md.eduincluziv.document.infrastructure.LocalFileStorageAdapter",
                "md.eduincluziv.notification.SpringMailEmailGateway",
                "md.eduincluziv.report.render.PdfBoxRendererAdapter",
                "md.eduincluziv.dossier.facade.StudentDossierFacade",
                "md.eduincluziv.document.access.SecureDocumentAccessProxy",
                "md.eduincluziv.report.render.ReportRendererDecorator",
                "md.eduincluziv.educationplan.domain.ObjectiveGroup",
                "md.eduincluziv.appointment.domain.AppointmentScheduleStrategy",
                "md.eduincluziv.notification.event.EmailNotificationObserver",
                "md.eduincluziv.report.generator.AbstractReportGenerator",
                "md.eduincluziv.document.validator.DocumentValidationChain",
                "md.eduincluziv.educationplan.domain.EducationPlanState",
                "md.eduincluziv.user.command.CommandExecutor");
    }

    private static JavaClasses importProductionClasses() throws IOException {
        if (!java.nio.file.Files.isDirectory(PRODUCTION_CLASSES)) {
            throw new IOException("Production bytecode was not compiled at " + PRODUCTION_CLASSES.toAbsolutePath());
        }
        return new ClassFileImporter().importPath(PRODUCTION_CLASSES);
    }

    private static List<JavaClass> asList(JavaClasses classes) {
        List<JavaClass> result = new ArrayList<>();
        classes.forEach(result::add);
        return result;
    }

    private static void printRuleSummary(
            int productionClassCount,
            ArchitectureRatchet.Result result,
            int queryViolationCount) {
        System.out.println("Architecture inventory: " + productionClassCount
                + " compiled production classes; query ownership violations=" + queryViolationCount);
        result.ruleCounts().forEach((ruleId, count) -> System.out.println(ruleId
                + " current=" + count.currentViolations()
                + " temporaryBaseline=" + count.baselineEntries()
                + " unexpected=" + count.unexpectedViolations()
                + " status=" + count.status()));
        System.out.println("Architecture overall status: " + result.overallStatus());
    }

    private static void printViolationEvidence(ArchitectureViolation violation) {
        String row = String.join("\t", List.of(
                violation.id(), violation.ruleId(), violation.source(), violation.target(), violation.description(),
                violation.evidence(), violation.owningModule(), violation.migrationGroup(),
                violation.removalCondition()).stream().map(value -> value.replace("\t", " ")).toList());
        System.out.println("ARCH-VIOLATION\t" + row);
    }
}
