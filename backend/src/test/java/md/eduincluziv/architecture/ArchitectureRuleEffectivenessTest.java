package md.eduincluziv.architecture;

import static org.assertj.core.api.Assertions.assertThat;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

import md.eduincluziv.assessment.entity.Assessment;
import md.eduincluziv.assessment.queryfixture.DynamicQueryFixture;
import md.eduincluziv.assessment.repository.IllegalCrossOwnerQueryFixture;
import md.eduincluziv.assessment.repository.NamedCrossOwnerQueryFixture;
import md.eduincluziv.blog.service.BlogCycleFixture;
import md.eduincluziv.common.event.IllegalCommonBusinessDependencyFixture;
import md.eduincluziv.common.event.DomainEvent;
import md.eduincluziv.common.audit.AuditRecorder;
import md.eduincluziv.config.AuthenticationConfiguration;
import md.eduincluziv.dossier.facade.IllegalInternalServiceFixture;
import md.eduincluziv.dossier.facade.AllowedDossierPublicApiFixture;
import md.eduincluziv.document.service.DocumentService;
import md.eduincluziv.educationplan.domain.IllegalDomainPersistenceFixture;
import md.eduincluziv.educationplan.domain.IllegalDomainPresentationFixture;
import md.eduincluziv.educationplan.controller.EducationPlanController;
import md.eduincluziv.educationplan.service.IllegalServiceControllerFixture;
import md.eduincluziv.notification.service.IllegalCrossOwnerRepositoryFixture;
import md.eduincluziv.notification.service.AllowedUserEventDependencyFixture;
import md.eduincluziv.regulation.service.RegulationCycleFixture;
import md.eduincluziv.report.service.IllegalCrossOwnerEntityFixture;
import md.eduincluziv.report.service.IllegalDirectPdfBoxFixture;
import md.eduincluziv.student.api.IllegalStudentPersistenceApiFixture;
import md.eduincluziv.student.api.StudentAccessQuery;
import md.eduincluziv.student.api.StudentAccessSummary;
import md.eduincluziv.student.api.ValidStudentQueryFixture;
import md.eduincluziv.student.controller.StudentController;
import md.eduincluziv.student.controller.IllegalControllerRepositoryFixture;
import md.eduincluziv.student.entity.Student;
import md.eduincluziv.student.entity.StudentSpecialistAssignment;
import md.eduincluziv.student.repository.StudentRepository;
import md.eduincluziv.student.service.StudentService;
import md.eduincluziv.student.service.StudentSupportCycleFixture;
import md.eduincluziv.student.service.IllegalSharedCommonDependencyFixture;
import md.eduincluziv.student.service.IllegalAnnotatedServicePrincipalFixture;
import md.eduincluziv.user.api.UserAccessQuery;
import md.eduincluziv.common.security.ActorIdentity;
import md.eduincluziv.user.api.Role;
import md.eduincluziv.user.api.AccountStatus;
import md.eduincluziv.user.entity.UserAccount;
import md.eduincluziv.user.repository.UserAccountRepository;
import md.eduincluziv.user.service.UserAdministrationService;
import md.eduincluziv.user.service.UserConfigCycleFixture;
import md.eduincluziv.user.service.UserSecurityCycleFixture;
import md.eduincluziv.security.AuthenticatedUser;
import md.eduincluziv.security.SecurityUnapprovedOwnerApiFixture;
import md.eduincluziv.security.UnapprovedAuthApiDependencyFixture;
import md.eduincluziv.security.SessionRevocationService;
import md.eduincluziv.config.InitialAdminBootstrap;
import md.eduincluziv.common.logging.RequestCorrelationFilter;
import md.eduincluziv.user.event.UserRoleChangedEvent;

class ArchitectureRuleEffectivenessTest {
    @Test
    void arch01RejectsAControllerThatDependsOnARepository() {
        List<ArchitectureViolation> violations = analyze(IllegalControllerRepositoryFixture.class,
                StudentRepository.class, StudentService.class);
        assertViolation(violations, "ARCH-01", IllegalControllerRepositoryFixture.class.getName(),
                StudentRepository.class.getName());
    }

    @Test
    void arch02RejectsANewCrossModuleRepositoryDependency() {
        List<ArchitectureViolation> violations = analyze(IllegalCrossOwnerRepositoryFixture.class,
                StudentRepository.class);
        assertViolation(violations, "ARCH-02", IllegalCrossOwnerRepositoryFixture.class.getName(),
                StudentRepository.class.getName());
    }

    @Test
    void arch03RejectsACrossModulePersistenceEntityDependency() {
        List<ArchitectureViolation> violations = analyze(IllegalCrossOwnerEntityFixture.class, Student.class);
        assertViolation(violations, "ARCH-03", IllegalCrossOwnerEntityFixture.class.getName(), Student.class.getName());
    }

    @Test
    void arch04RejectsAnInternalServiceDependency() {
        List<ArchitectureViolation> violations = analyze(IllegalInternalServiceFixture.class, StudentService.class);
        assertViolation(violations, "ARCH-04", IllegalInternalServiceFixture.class.getName(),
                StudentService.class.getName());
    }

    @Test
    void arch04AllowsOnlyTheExplicitOwnerApiDependencyForDossier() {
        List<ArchitectureViolation> violations = analyze(
                AllowedDossierPublicApiFixture.class, ValidStudentQueryFixture.class);
        assertThat(violations).noneMatch(violation ->
                violation.ruleId().equals("ARCH-04")
                        && violation.source().equals(AllowedDossierPublicApiFixture.class.getName()));
    }

    @Test
    void arch05DetectsANewBusinessModuleCycle() {
        List<ArchitectureViolation> violations = analyze(BlogCycleFixture.class, RegulationCycleFixture.class);
        assertThat(violations).filteredOn(violation -> violation.ruleId().equals("ARCH-05"))
                .extracting(ArchitectureViolation::source)
                .contains(BlogCycleFixture.class.getName(), RegulationCycleFixture.class.getName());
    }

    @Test
    void arch05ChecksCyclesThatPassThroughCommonConfigAndSecurity() {
        List<ArchitectureViolation> commonCycle = analyze(
                IllegalCommonBusinessDependencyFixture.class,
                StudentSupportCycleFixture.class,
                StudentRepository.class,
                DomainEvent.class);
        assertThat(commonCycle).filteredOn(violation -> violation.ruleId().equals("ARCH-05"))
                .extracting(ArchitectureViolation::source)
                .contains(IllegalCommonBusinessDependencyFixture.class.getName(), StudentSupportCycleFixture.class.getName());

        List<ArchitectureViolation> configCycle = analyze(
                AuthenticationConfiguration.class,
                UserConfigCycleFixture.class,
                UserAccountRepository.class);
        assertThat(configCycle).filteredOn(violation -> violation.ruleId().equals("ARCH-05"))
                .extracting(ArchitectureViolation::source)
                .contains(AuthenticationConfiguration.class.getName(), UserConfigCycleFixture.class.getName());

        List<ArchitectureViolation> securityCycle = analyze(
                AuthenticatedUser.class,
                UserSecurityCycleFixture.class,
                UserAccount.class,
                Role.class);
        assertThat(securityCycle).filteredOn(violation -> violation.ruleId().equals("ARCH-05"))
                .extracting(ArchitectureViolation::source)
                .contains(AuthenticatedUser.class.getName(), UserSecurityCycleFixture.class.getName());
    }

    @Test
    void arch06RejectsDomainDependencyOnPresentation() {
        List<ArchitectureViolation> violations = analyze(IllegalDomainPresentationFixture.class);
        assertViolation(violations, "ARCH-06", IllegalDomainPresentationFixture.class.getName(),
                "md.eduincluziv.educationplan.controller.EducationPlanController");
    }

    @Test
    void arch07RejectsDomainDependencyOnPersistence() {
        List<ArchitectureViolation> violations = analyze(IllegalDomainPersistenceFixture.class);
        assertViolation(violations, "ARCH-07", IllegalDomainPersistenceFixture.class.getName(),
                "md.eduincluziv.educationplan.repository.EducationPlanRepository");
    }

    @Test
    void arch07RejectsBusinessImplementationDependingOnItsController() {
        List<ArchitectureViolation> violations = analyze(
                IllegalServiceControllerFixture.class, EducationPlanController.class);
        assertViolation(violations, "ARCH-07", IllegalServiceControllerFixture.class.getName(),
                EducationPlanController.class.getName());
    }

    @Test
    void arch08RejectsThirdPartyPdfCallsOutsideTheRendererBoundary() {
        List<ArchitectureViolation> violations = analyze(IllegalDirectPdfBoxFixture.class);
        assertThat(violations).anySatisfy(violation -> {
            assertThat(violation.ruleId()).isEqualTo("ARCH-08");
            assertThat(violation.source()).isEqualTo(IllegalDirectPdfBoxFixture.class.getName());
            assertThat(violation.target()).isEqualTo("org.apache.pdfbox.pdmodel.PDDocument");
        });
    }

    @Test
    void arch09RejectsCommonDependingOnBusinessPersistence() {
        List<ArchitectureViolation> violations = analyze(IllegalCommonBusinessDependencyFixture.class,
                StudentRepository.class);
        assertViolation(violations, "ARCH-09", IllegalCommonBusinessDependencyFixture.class.getName(),
                StudentRepository.class.getName());
    }

    @Test
    void arch09RejectsBusinessServicesDependingOnSecurityInternals() {
        List<ArchitectureViolation> violations = analyze(
                DocumentService.class, IllegalAnnotatedServicePrincipalFixture.class, AuthenticatedUser.class);
        assertThat(violations).noneMatch(violation -> violation.ruleId().equals("ARCH-09")
                && violation.source().equals(DocumentService.class.getName())
                && violation.target().equals(AuthenticatedUser.class.getName()));
        assertViolation(violations, "ARCH-09", IllegalAnnotatedServicePrincipalFixture.class.getName(),
                AuthenticatedUser.class.getName());
    }

    @Test
    void arch09PermitsAControllerToAdaptTheAuthenticatedPrincipal() {
        List<ArchitectureViolation> violations = analyze(StudentController.class, AuthenticatedUser.class);
        assertThat(violations).noneMatch(violation ->
                violation.ruleId().equals("ARCH-09")
                        && violation.source().equals(StudentController.class.getName())
                        && violation.target().equals(AuthenticatedUser.class.getName()));
    }

    @Test
    void arch09RejectsUnapprovedSharedAndSupportApiDependencies() {
        List<ArchitectureViolation> violations = analyze(
                SecurityUnapprovedOwnerApiFixture.class,
                RequestCorrelationFilter.class,
                ValidStudentQueryFixture.class);
        assertViolation(violations, "ARCH-09", SecurityUnapprovedOwnerApiFixture.class.getName(),
                RequestCorrelationFilter.class.getName());
        assertViolation(violations, "ARCH-09", SecurityUnapprovedOwnerApiFixture.class.getName(),
                ValidStudentQueryFixture.class.getName());

        List<ArchitectureViolation> businessCommon = analyze(
                IllegalSharedCommonDependencyFixture.class, RequestCorrelationFilter.class);
        assertViolation(businessCommon, "ARCH-09", IllegalSharedCommonDependencyFixture.class.getName(),
                RequestCorrelationFilter.class.getName());

        List<ArchitectureViolation> unapprovedAuthApi = analyze(
                UnapprovedAuthApiDependencyFixture.class,
                md.eduincluziv.auth.api.UnapprovedAuthApiFixture.class);
        assertViolation(unapprovedAuthApi, "ARCH-09", UnapprovedAuthApiDependencyFixture.class.getName(),
                md.eduincluziv.auth.api.UnapprovedAuthApiFixture.class.getName());
    }

    @Test
    void arch09AllowsOnlyTheNamedBootstrapAuthenticationAndSessionContracts() {
        List<ArchitectureViolation> violations = analyze(
                AuthenticationConfiguration.class,
                InitialAdminBootstrap.class,
                SessionRevocationService.class,
                md.eduincluziv.user.api.AccountAuthenticationOperations.class,
                md.eduincluziv.user.api.AccountStatus.class,
                md.eduincluziv.user.api.AdministratorBootstrapOperations.class,
                md.eduincluziv.user.api.UserResponse.class,
                md.eduincluziv.user.api.Role.class,
                md.eduincluziv.common.security.SessionManagementOperations.class,
                md.eduincluziv.common.security.SessionSummary.class);
        assertThat(violations).noneMatch(violation -> violation.ruleId().equals("ARCH-09")
                && (violation.source().equals(AuthenticationConfiguration.class.getName())
                || violation.source().equals(InitialAdminBootstrap.class.getName())
                || violation.source().equals(SessionRevocationService.class.getName())));
    }

    @Test
    void arch09AllowsTheExactAuditRecorderContractAndKeepsOtherCommonTypesBlocked() {
        List<ArchitectureViolation> allowed = analyze(UserAdministrationService.class, AuditRecorder.class);
        assertThat(allowed).noneMatch(violation ->
                violation.ruleId().equals("ARCH-09")
                        && violation.source().equals(UserAdministrationService.class.getName())
                        && violation.target().equals(AuditRecorder.class.getName()));

        List<ArchitectureViolation> rejected = analyze(
                IllegalSharedCommonDependencyFixture.class, RequestCorrelationFilter.class);
        assertViolation(rejected, "ARCH-09", IllegalSharedCommonDependencyFixture.class.getName(),
                RequestCorrelationFilter.class.getName());
    }

    @Test
    void arch04AllowsRoleValuesInTheNamedPublicUserEventContract() {
        List<ArchitectureViolation> violations = analyze(
                AllowedUserEventDependencyFixture.class, UserRoleChangedEvent.class, Role.class);
        assertThat(violations).noneMatch(violation ->
                violation.ruleId().equals("ARCH-04")
                        && violation.source().equals(AllowedUserEventDependencyFixture.class.getName()));
        assertThat(violations).noneMatch(violation ->
                violation.ruleId().equals("ARCH-04")
                        && violation.source().equals(UserRoleChangedEvent.class.getName()));
    }

    @Test
    void publicApiChecksRejectDirectAndNestedPersistenceEntityExposure() {
        JavaClasses classes = new ClassFileImporter().importClasses(
                IllegalStudentPersistenceApiFixture.class, Student.class);
        List<ArchitectureViolation> violations = PublicApiBoundaryScanner.scan(classes);
        assertThat(violations).anySatisfy(violation -> {
            assertThat(violation.ruleId()).isEqualTo("ARCH-03");
            assertThat(violation.source()).isEqualTo(IllegalStudentPersistenceApiFixture.class.getName());
            assertThat(violation.target()).isEqualTo(Student.class.getName());
        });
    }

    @Test
    void publicApiChecksAcceptUserAuthenticationContractsWithoutPersistenceTypes() {
        JavaClasses classes = new ClassFileImporter().importClasses(
                UserAccessQuery.class,
                md.eduincluziv.user.api.AccountStatus.class,
                md.eduincluziv.user.api.AccountAuthenticationOperations.class,
                md.eduincluziv.user.api.AdministratorBootstrapOperations.class,
                md.eduincluziv.user.api.CreateUserRequest.class,
                md.eduincluziv.user.api.UserResponse.class,
                Role.class);
        assertThat(PublicApiBoundaryScanner.scan(classes)).isEmpty();

        JavaClasses internalClasses = new ClassFileImporter().importClasses(
                md.eduincluziv.user.api.IllegalUserDomainApiFixture.class, UserAccount.class);
        assertThat(PublicApiBoundaryScanner.scan(internalClasses)).anySatisfy(violation -> {
            assertThat(violation.ruleId()).isEqualTo("ARCH-03");
            assertThat(violation.source())
                    .isEqualTo(md.eduincluziv.user.api.IllegalUserDomainApiFixture.class.getName());
            assertThat(violation.target()).isEqualTo(UserAccount.class.getName());
        });
    }

    @Test
    void publicApiChecksAcceptNestedImmutableOwnerDtos() {
        JavaClasses classes = new ClassFileImporter().importClasses(ValidStudentQueryFixture.class);
        assertThat(PublicApiBoundaryScanner.scan(classes)).isEmpty();
    }

    @Test
    void publicApiChecksAcceptStudentAccessContractsWithoutPersistenceTypes() {
        JavaClasses classes = new ClassFileImporter().importClasses(
                StudentAccessQuery.class, StudentAccessSummary.class, ActorIdentity.class, Role.class);
        assertThat(PublicApiBoundaryScanner.scan(classes)).isEmpty();
    }

    @Test
    void supportedQueryScanDetectsCrossOwnerJpqlAssignments() throws IOException {
        JavaClasses classes = new ClassFileImporter().importClasses(
                IllegalCrossOwnerQueryFixture.class, NamedCrossOwnerQueryFixture.class,
                Assessment.class, StudentSpecialistAssignment.class);
        QueryOwnershipScanner.QueryOwnershipResult result = QueryOwnershipScanner.scan(
                Path.of("src/test/java/md/eduincluziv/assessment/repository"), classes);
        assertThat(result.unsupportedQueries()).isEmpty();
        assertThat(result.violations()).anySatisfy(violation -> {
            assertThat(violation.ruleId()).isEqualTo("ARCH-03");
            assertThat(violation.source()).isEqualTo(IllegalCrossOwnerQueryFixture.class.getName());
            assertThat(violation.target()).isEqualTo("entity:StudentSpecialistAssignment");
            assertThat(violation.id()).contains("#findWithStudentAssignment->");
        });
        assertThat(result.violations()).extracting(ArchitectureViolation::target)
                .contains("table:student_specialist_assignments", "entity:StudentSpecialistAssignment");
        assertThat(result.violations()).anySatisfy(violation -> {
            assertThat(violation.source()).isEqualTo(NamedCrossOwnerQueryFixture.class.getName());
            assertThat(violation.id()).contains("#named:Assessment.crossOwnerAssignmentRead->");
        });
    }

    @Test
    void queryScanMarksNonLiteralQueryConstructionAsUnsupported() throws IOException {
        JavaClasses classes = new ClassFileImporter().importClasses(DynamicQueryFixture.class, Assessment.class);
        QueryOwnershipScanner.QueryOwnershipResult result = QueryOwnershipScanner.scan(
                Path.of("src/test/java/md/eduincluziv/assessment/queryfixture"), classes);
        assertThat(result.violations()).isEmpty();
        assertThat(result.unsupportedQueries())
                .singleElement()
                .asString()
                .contains("DynamicQueryFixture.java", "dynamic or not a static Java string literal");
    }

    @Test
    void ratchetRejectsAnUnbaselinedViolation() {
        ArchitectureViolation violation = sampleViolation("ARCH-02", "module.Consumer", "module.Repository");
        ArchitectureRatchet.Result result = ArchitectureRatchet.compare(List.of(violation), List.of());
        assertThat(result.passed()).isFalse();
        assertThat(result.unexpected()).containsExactly(violation);
    }

    @Test
    void ratchetFindsAdditionalEdgesFromAnAlreadyAffectedClass() {
        ArchitectureViolation existing = sampleViolation("ARCH-02", "module.Consumer", "module.RepositoryA");
        ArchitectureViolation added = sampleViolation("ARCH-02", "module.Consumer", "module.RepositoryB");
        ArchitectureRatchet.Result result = ArchitectureRatchet.compare(
                List.of(existing, added), List.of(ArchitectureBaselineEntry.from(existing)));
        assertThat(result.unexpected()).containsExactly(added);
    }

    @Test
    void ratchetReportsResolvedEntriesAsObsoleteUntilTheyAreRemoved() {
        ArchitectureViolation resolved = sampleViolation("ARCH-03", "module.Consumer", "module.Entity");
        ArchitectureRatchet.Result result = ArchitectureRatchet.compare(
                List.of(), List.of(ArchitectureBaselineEntry.from(resolved)));
        assertThat(result.passed()).isFalse();
        assertThat(result.obsolete()).extracting(ArchitectureBaselineEntry::id).containsExactly(resolved.id());
    }

    @Test
    void aRemovedViolationCannotBeReintroducedWithoutAVisibleBaselineChange() {
        ArchitectureViolation removedEarlier = sampleViolation("ARCH-04", "module.Consumer", "module.InternalService");
        ArchitectureRatchet.Result result = ArchitectureRatchet.compare(List.of(removedEarlier), List.of());
        assertThat(result.unexpected()).extracting(ArchitectureViolation::id).containsExactly(removedEarlier.id());
    }

    @Test
    void ratchetPassesStrictlyWhenNoViolationsOrBaselineEntriesRemain() {
        ArchitectureRatchet.Result result = ArchitectureRatchet.compare(List.of(), List.of());
        assertThat(result.passed()).isTrue();
        assertThat(result.overallStatus()).isEqualTo("PASS_STRICT");
    }

    @Test
    void ratchetKeepsExistingExceptionsVisibleAndMetadataAuditable() {
        ArchitectureViolation existing = sampleViolation("ARCH-02", "module.Consumer", "module.Repository");
        ArchitectureRatchet.Result result = ArchitectureRatchet.compare(
                List.of(existing), List.of(ArchitectureBaselineEntry.from(existing)));
        assertThat(result.passed()).isTrue();
        assertThat(result.overallStatus()).isEqualTo("PASS_WITH_TEMPORARY_BASELINE");
        assertThat(result.ruleCounts().get("ARCH-02").baselineEntries()).isEqualTo(1);
    }

    private static List<ArchitectureViolation> analyze(Class<?>... fixtureClasses) {
        return ArchitectureRuleEngine.analyzeDependencies(new ClassFileImporter().importClasses(fixtureClasses));
    }

    private static void assertViolation(
            List<ArchitectureViolation> violations,
            String ruleId,
            String source,
            String target) {
        assertThat(violations).anyMatch(violation -> violation.ruleId().equals(ruleId)
                && violation.source().equals(source) && violation.target().equals(target));
    }

    private static ArchitectureViolation sampleViolation(String ruleId, String source, String target) {
        return new ArchitectureViolation(
                ruleId + "|" + source + "->" + target,
                ruleId,
                source,
                target,
                "Synthetic test violation",
                "ArchitectureRuleEffectivenessTest fixture",
                "student",
                "E-TEST",
                "Remove this test-only edge.");
    }
}
