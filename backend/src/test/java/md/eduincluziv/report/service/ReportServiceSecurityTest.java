package md.eduincluziv.report.service;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.anyList;
import java.time.Clock;
import java.io.IOException;
import java.io.InputStream;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import md.eduincluziv.assessment.repository.AssessmentRepository;
import md.eduincluziv.common.audit.AuditRecorder;
import md.eduincluziv.common.exception.ApiException;
import md.eduincluziv.document.infrastructure.DocumentStorage;
import md.eduincluziv.report.domain.AnnualReportPeriodStrategy;
import md.eduincluziv.report.domain.MonthlyReportPeriodStrategy;
import md.eduincluziv.report.domain.ReportPeriod;
import md.eduincluziv.report.domain.ReportPeriodStrategyRegistry;
import md.eduincluziv.report.domain.ReportStatus;
import md.eduincluziv.report.domain.ReportType;
import md.eduincluziv.report.domain.SemesterReportPeriodStrategy;
import md.eduincluziv.report.domain.WeeklyReportPeriodStrategy;
import md.eduincluziv.report.dto.CreateReportRequest;
import md.eduincluziv.report.entity.ReportRecord;
import md.eduincluziv.report.factory.InstitutionalModuleFactory;
import md.eduincluziv.report.factory.InstitutionalReportCreator;
import md.eduincluziv.report.factory.PsychologistModuleFactory;
import md.eduincluziv.report.factory.PsychologicalReportCreator;
import md.eduincluziv.report.factory.PsychopedagogueModuleFactory;
import md.eduincluziv.report.factory.PsychopedagogicalReportCreator;
import md.eduincluziv.report.factory.ReportCreatorRegistry;
import md.eduincluziv.report.factory.ReportModuleFactoryRegistry;
import md.eduincluziv.report.factory.SupportTeacherModuleFactory;
import md.eduincluziv.report.factory.SupportTeacherReportCreator;
import md.eduincluziv.report.render.ReportRenderer;
import md.eduincluziv.report.repository.ReportRepository;
import md.eduincluziv.security.AuthenticatedUser;
import md.eduincluziv.session.repository.ProfessionalSessionRepository;
import md.eduincluziv.student.domain.StudentStatus;
import md.eduincluziv.student.entity.Student;
import md.eduincluziv.student.repository.StudentRepository;
import md.eduincluziv.student.service.StudentAccessPolicy;
import md.eduincluziv.user.api.Role;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.support.TransactionSynchronizationManager;

class ReportServiceSecurityTest {
    @AfterEach void clearSynchronization() {
        if (TransactionSynchronizationManager.isSynchronizationActive())
            TransactionSynchronizationManager.clearSynchronization();
    }

    @Test void unauthorizedGenerationStopsBeforeStudentLookupStatisticsRenderingOrStorage() {
        var repos = repositories();
        var policy = mock(StudentAccessPolicy.class);
        doThrow(new ApiException(org.springframework.http.HttpStatus.NOT_FOUND, "STUDENT_NOT_FOUND", "Not found."))
                .when(policy).requireStudentAssignment(any(), any());
        var renderer = mock(ReportRenderer.class);
        var storage = mock(DocumentStorage.class);
        var service = service(repos, policy, renderer, storage, mock(ApplicationEventPublisher.class));
        var actor = actor(Role.PSYCHOLOGIST);

        assertThatThrownBy(() -> service.create(actor, request(ReportType.PSYCHOLOGICAL)))
                .isInstanceOf(ApiException.class);
        verifyNoInteractions(renderer, storage, repos.studentRepository, repos.assessments, repos.sessions);
    }

    @Test void unauthorizedStudentCannotSearchReportMetadata() {
        var repos = repositories();
        var policy = mock(StudentAccessPolicy.class);
        doThrow(new ApiException(org.springframework.http.HttpStatus.NOT_FOUND, "STUDENT_NOT_FOUND", "Not found."))
                .when(policy).requireStudentAssignment(any(), any());
        var service = service(repos, policy, mock(ReportRenderer.class), mock(DocumentStorage.class),
                mock(ApplicationEventPublisher.class));

        assertThatThrownBy(() -> service.list(actor(Role.PSYCHOLOGIST), UUID.randomUUID(), null, null, 0, 25))
                .isInstanceOf(ApiException.class);
        verifyNoInteractions(repos.reports);
    }

    @Test void reportHistoryWithoutStudentFilterListsTheCreatorsAggregateReports() {
        var repos = repositories();
        var actor = actor(Role.PSYCHOLOGIST);
        var expected = new org.springframework.data.domain.PageImpl<ReportRecord>(List.of(),
                org.springframework.data.domain.PageRequest.of(0, 25), 0);
        when(repos.reports.findForCreator(eq(actor.id()), eq(ReportStatus.READY),
                eq(ReportType.PSYCHOLOGICAL), eq(null), any())).thenReturn(expected);
        var service = service(repos, mock(StudentAccessPolicy.class), mock(ReportRenderer.class),
                mock(DocumentStorage.class), mock(ApplicationEventPublisher.class));

        var result = service.list(actor, null, null, null, 0, 25);

        assertThat(result.getTotalElements()).isZero();
        verify(repos.reports).findForCreator(eq(actor.id()), eq(ReportStatus.READY),
                eq(ReportType.PSYCHOLOGICAL), eq(null), any());
        verify(repos.reports, never()).findForStudent(any(), any(), any(), any(), any());
    }

    @Test void reportStudentSearchReturnsOnlyTheMinimalProjectionForAnyActiveProfessional() {
        var repos = repositories();
        var student = new Student("SEARCH-001", "Fictional", "Student", LocalDate.of(2014, 1, 1),
                StudentStatus.NORMAL, null, UUID.randomUUID(), Instant.now());
        when(repos.studentRepository.findAllVisibleStudents(eq("%student%"), eq(null), eq(null), eq(false), any()))
                .thenReturn(new org.springframework.data.domain.PageImpl<>(List.of(student),
                        org.springframework.data.domain.PageRequest.of(0, 10), 1));
        var access = mock(StudentAccessPolicy.class);
        var service = service(repos, access, mock(ReportRenderer.class), mock(DocumentStorage.class),
                mock(ApplicationEventPublisher.class));
        when(access.requireProfessional(any())).thenReturn(Role.PSYCHOPEDAGOGUE);

        var result = service.findStudentOptions(actor(Role.PSYCHOPEDAGOGUE), "Student", 0, 10);

        assertThat(result.getTotalElements()).isEqualTo(1);
        assertThat(result.getContent().getFirst().id()).isEqualTo(student.getId());
        assertThat(result.getContent().getFirst().firstName()).isEqualTo("Fictional");
        assertThat(result.getContent().getFirst().lastName()).isEqualTo("Student");
        assertThat(result.getContent().getFirst().registrationCode()).isEqualTo("SEARCH-001");
        verify(access).requireProfessional(any());
        verifyNoInteractions(repos.assessments, repos.sessions, repos.reports);
    }

    @Test void specialistCannotGenerateAnotherRoleReport() {
        var repos = repositories();
        var renderer = mock(ReportRenderer.class);
        var storage = mock(DocumentStorage.class);
        var access = mock(StudentAccessPolicy.class);
        var service = service(repos, access, renderer, storage,
                mock(ApplicationEventPublisher.class));
        when(access.requireProfessional(any())).thenReturn(Role.SUPPORT_TEACHER);

        assertThatThrownBy(() -> service.create(actor(Role.SUPPORT_TEACHER), request(ReportType.PSYCHOLOGICAL)))
                .isInstanceOf(ApiException.class)
                .extracting(exception -> ((ApiException) exception).getCode()).isEqualTo("REPORT_TYPE_FORBIDDEN");
        verifyNoInteractions(repos.studentRepository, repos.assessments, repos.sessions, renderer, storage);
    }

    @Test void institutionalGenerationFailsClosedBeforeAnySourceQuery() {
        var repos = repositories();
        var policy = mock(StudentAccessPolicy.class);
        var service = service(repos, policy, mock(ReportRenderer.class), mock(DocumentStorage.class),
                mock(ApplicationEventPublisher.class));

        assertThatThrownBy(() -> service.create(actor(Role.ADMIN), request(ReportType.INSTITUTIONAL)))
                .isInstanceOf(ApiException.class)
                .extracting(exception -> ((ApiException) exception).getCode())
                .isEqualTo("INSTITUTIONAL_REPORT_POLICY_UNCONFIGURED");
        verifyNoInteractions(repos.studentRepository, repos.assessments, repos.sessions);
    }

    @Test void revokedStudentAssignmentAfterGenerationDeniesDownloadBeforePrivateArtifactRead() throws Exception {
        var repos = repositories();
        UUID studentId = UUID.randomUUID();
        UUID reportId = UUID.randomUUID();
        String key = UUID.randomUUID().toString();
        when(repos.reports.findByIdAndStatus(reportId, ReportStatus.READY)).thenReturn(Optional.of(new ReportRecord(
                ReportType.PSYCHOLOGICAL, ReportPeriod.MONTHLY, LocalDate.of(2024, 2, 1),
                LocalDate.of(2024, 2, 29), "2023-2024", studentId, UUID.randomUUID(), Instant.now(), key)));
        var policy = mock(StudentAccessPolicy.class);
        doThrow(new ApiException(org.springframework.http.HttpStatus.NOT_FOUND, "STUDENT_NOT_FOUND", "Not found."))
                .when(policy).requireStudentAssignment(any(), eq(studentId));
        var storage = mock(DocumentStorage.class);
        var service = service(repos, policy, mock(ReportRenderer.class), storage,
                mock(ApplicationEventPublisher.class));

        assertThatThrownBy(() -> service.download(actor(Role.PSYCHOLOGIST), reportId))
                .isInstanceOf(ApiException.class);
        verify(storage, never()).read(anyString());
    }

    @Test void anotherProfessionalRoleCannotDownloadAReportEvenWithStudentAssignment() throws Exception {
        var repos = repositories();
        UUID studentId = UUID.randomUUID();
        UUID reportId = UUID.randomUUID();
        when(repos.reports.findByIdAndStatus(reportId, ReportStatus.READY)).thenReturn(Optional.of(new ReportRecord(
                ReportType.PSYCHOLOGICAL, ReportPeriod.MONTHLY, LocalDate.of(2024, 2, 1),
                LocalDate.of(2024, 2, 29), "2023-2024", studentId, UUID.randomUUID(), Instant.now(),
                UUID.randomUUID().toString())));
        var storage = mock(DocumentStorage.class);
        var access = mock(StudentAccessPolicy.class);
        var service = service(repos, access, mock(ReportRenderer.class), storage,
                mock(ApplicationEventPublisher.class));
        when(access.requireProfessional(any())).thenReturn(Role.SUPPORT_TEACHER);

        assertThatThrownBy(() -> service.download(actor(Role.SUPPORT_TEACHER), reportId))
                .isInstanceOf(ApiException.class)
                .extracting(exception -> ((ApiException) exception).getCode()).isEqualTo("REPORT_TYPE_FORBIDDEN");
        verify(storage, never()).read(anyString());
    }

    @Test void successfulArtifactDownloadWritesMinimalSensitiveAccessAudit() throws Exception {
        var repos = repositories();
        UUID studentId = UUID.randomUUID();
        UUID reportId = UUID.randomUUID();
        var actor = actor(Role.PSYCHOLOGIST);
        var report = new ReportRecord(
                ReportType.PSYCHOLOGICAL, ReportPeriod.MONTHLY, LocalDate.of(2024, 2, 1),
                LocalDate.of(2024, 2, 29), "2023-2024", studentId, actor.id(), Instant.now(),
                UUID.randomUUID().toString());
        when(repos.reports.findByIdAndStatus(reportId, ReportStatus.READY)).thenReturn(Optional.of(report));
        var storage = mock(DocumentStorage.class);
        when(storage.read(anyString())).thenReturn(new java.io.ByteArrayInputStream("private pdf".getBytes()));
        var audit = mock(AuditRecorder.class);
        var service = service(repos, mock(StudentAccessPolicy.class), mock(ReportRenderer.class), storage,
                mock(ApplicationEventPublisher.class), audit);

        var downloaded = service.download(actor, reportId);

        assertThat(downloaded.content()).isEqualTo("private pdf".getBytes());
        assertThat(downloaded.filename()).isEqualTo("report-" + report.getId() + ".pdf");
        assertThat(downloaded.mediaType()).isEqualTo("application/pdf");
        verify(audit).recordSensitiveAccess(actor.id(), "REPORT_DOWNLOADED", "REPORT", report.getId(), "SUCCEEDED");
    }

    @Test void eventIsPublishedOnlyAfterSuccessfulTransactionCommit() throws Exception {
        var repos = repositories();
        UUID studentId = UUID.randomUUID();
        when(repos.studentRepository.findByIdAndArchivedAtIsNull(studentId)).thenReturn(Optional.of(
                new Student("TEST-REPORT", "Fictional", "Student", LocalDate.of(2014, 1, 1),
                        StudentStatus.CES, null, UUID.randomUUID(), Instant.now())));
        when(repos.assessments.countReportableByStudentAndPeriod(any(), any(), any(), any())).thenReturn(1L);
        when(repos.sessions.countReportableByStudentAndPeriod(any(), any(), any(), any())).thenReturn(2L);
        when(repos.reports.saveAndFlush(any(ReportRecord.class))).thenAnswer(invocation -> invocation.getArgument(0));
        var access = mock(StudentAccessPolicy.class);
        var storage = mock(DocumentStorage.class);
        var events = mock(ApplicationEventPublisher.class);
        var service = service(repos, access, mockRenderer(), storage, events);
        TransactionSynchronizationManager.initSynchronization();

        service.create(actor(Role.PSYCHOLOGIST), new CreateReportRequest(ReportType.PSYCHOLOGICAL,
                ReportPeriod.MONTHLY, LocalDate.of(2024, 2, 29), studentId));

        verify(events, never()).publishEvent(any(Object.class));
        TransactionSynchronizationManager.getSynchronizations().forEach(sync -> sync.afterCommit());
        verify(events).publishEvent(any(md.eduincluziv.report.event.ReportGeneratedEvent.class));
    }

    @Test void aggregateReportDefaultsToEveryActiveStudentAndStoresAnAggregateScope() throws Exception {
        var repos = repositories();
        var firstStudent = new Student("AGG-001", "Fictional", "First", LocalDate.of(2014, 1, 1),
                StudentStatus.CES, null, UUID.randomUUID(), Instant.now());
        var secondStudent = new Student("AGG-002", "Fictional", "Second", LocalDate.of(2015, 1, 1),
                StudentStatus.NORMAL, null, UUID.randomUUID(), Instant.now());
        when(repos.studentRepository.findAllByArchivedAtIsNullOrderByLastNameAscFirstNameAsc())
                .thenReturn(List.of(firstStudent, secondStudent));
        when(repos.assessments.countForStudentsAndPeriod(anyList(), any(), any()))
                .thenReturn(List.of(new md.eduincluziv.assessment.repository.ReportAssessmentCount(
                        firstStudent.getId(), 2L)));
        when(repos.sessions.countForStudentsAndPeriod(anyList(), any(), any()))
                .thenReturn(List.of(new md.eduincluziv.session.repository.ReportSessionCount(
                        secondStudent.getId(), 3L)));
        when(repos.reports.saveAndFlush(any(ReportRecord.class))).thenAnswer(invocation -> invocation.getArgument(0));
        var access = mock(StudentAccessPolicy.class);
        var renderer = mockRenderer();
        var storage = mock(DocumentStorage.class);
        var service = service(repos, access, renderer, storage, mock(ApplicationEventPublisher.class));
        TransactionSynchronizationManager.initSynchronization();

        var response = service.create(actor(Role.PSYCHOLOGIST), new CreateReportRequest(ReportType.PSYCHOLOGICAL,
                ReportPeriod.MONTHLY, LocalDate.of(2024, 2, 29), null, List.of()));

        assertThat(response.studentId()).isNull();
        var saved = org.mockito.ArgumentCaptor.forClass(ReportRecord.class);
        verify(repos.reports).saveAndFlush(saved.capture());
        assertThat(saved.getValue().getStudentId()).isNull();
        var rendered = org.mockito.ArgumentCaptor.forClass(md.eduincluziv.report.domain.ReportData.class);
        verify(renderer).render(rendered.capture());
        assertThat(rendered.getValue().statistics().assessmentCount()).isEqualTo(2);
        assertThat(rendered.getValue().statistics().professionalSessionCount()).isEqualTo(3);
        assertThat(rendered.getValue().sections().get(0).isTable()).isTrue();
        assertThat(rendered.getValue().sections().get(0).columns())
                .containsExactly("Student", "ID", "Registration code", "Assessments", "Sessions");
        assertThat(rendered.getValue().sections().get(0).rows())
                .anySatisfy(row -> assertThat(row).contains("First Fictional", firstStudent.getId().toString()))
                .anySatisfy(row -> assertThat(row).contains("Second Fictional", secondStudent.getId().toString()));
        verify(access, never()).requireStudentAssignment(any(), any());
    }

    @Test void renderingFailureDoesNotWriteArtifact() throws Exception {
        var repos = repositories();
        UUID studentId = UUID.randomUUID();
        prepareGeneration(repos, studentId);
        var renderer = mock(ReportRenderer.class);
        doThrow(new IOException("renderer details")).when(renderer).render(any());
        var storage = mock(DocumentStorage.class);
        var service = service(repos, mock(StudentAccessPolicy.class), renderer, storage,
                mock(ApplicationEventPublisher.class));

        assertThatThrownBy(() -> service.create(actor(Role.PSYCHOLOGIST), new CreateReportRequest(
                ReportType.PSYCHOLOGICAL, ReportPeriod.MONTHLY, LocalDate.of(2024, 2, 29), studentId)))
                .isInstanceOf(ApiException.class)
                .extracting(exception -> ((ApiException) exception).getCode()).isEqualTo("REPORT_RENDERING_FAILED");
        verifyNoInteractions(storage);
    }

    @Test void storageFailureReturnsSafeErrorAndAttemptsPartialFileCleanup() throws Exception {
        var repos = repositories();
        UUID studentId = UUID.randomUUID();
        prepareGeneration(repos, studentId);
        var storage = mock(DocumentStorage.class);
        doThrow(new IOException("private path details")).when(storage).store(anyString(), any(InputStream.class));
        var service = service(repos, mock(StudentAccessPolicy.class), mockRenderer(), storage,
                mock(ApplicationEventPublisher.class));

        assertThatThrownBy(() -> service.create(actor(Role.PSYCHOLOGIST), new CreateReportRequest(
                ReportType.PSYCHOLOGICAL, ReportPeriod.MONTHLY, LocalDate.of(2024, 2, 29), studentId)))
                .isInstanceOf(ApiException.class)
                .extracting(exception -> ((ApiException) exception).getCode()).isEqualTo("REPORT_STORAGE_FAILED");
        verify(storage).delete(anyString());
        verifyNoInteractions(repos.reports);
    }

    @Test void databaseRollbackCleansTheStoredReportArtifact() throws Exception {
        var repos = repositories();
        UUID studentId = UUID.randomUUID();
        prepareGeneration(repos, studentId);
        doThrow(new IllegalStateException("database details")).when(repos.reports).saveAndFlush(any(ReportRecord.class));
        var storage = mock(DocumentStorage.class);
        var service = service(repos, mock(StudentAccessPolicy.class), mockRenderer(), storage,
                mock(ApplicationEventPublisher.class));
        TransactionSynchronizationManager.initSynchronization();

        assertThatThrownBy(() -> service.create(actor(Role.PSYCHOLOGIST), new CreateReportRequest(
                ReportType.PSYCHOLOGICAL, ReportPeriod.MONTHLY, LocalDate.of(2024, 2, 29), studentId)))
                .isInstanceOf(IllegalStateException.class);
        TransactionSynchronizationManager.getSynchronizations().forEach(sync ->
                sync.afterCompletion(org.springframework.transaction.support.TransactionSynchronization.STATUS_ROLLED_BACK));
        verify(storage).delete(anyString());
    }

    private ReportRenderer mockRenderer() {
        ReportRenderer renderer = mock(ReportRenderer.class);
        try { when(renderer.render(any())).thenReturn("%PDF-1.7".getBytes(java.nio.charset.StandardCharsets.US_ASCII)); }
        catch (java.io.IOException exception) { throw new IllegalStateException(exception); }
        return renderer;
    }
    private void prepareGeneration(Repos repos, UUID studentId) {
        when(repos.studentRepository.findByIdAndArchivedAtIsNull(studentId)).thenReturn(Optional.of(
                new Student("TEST-REPORT-" + studentId.toString().substring(0, 8), "Fictional", "Student",
                        LocalDate.of(2014, 1, 1), StudentStatus.CES, null, UUID.randomUUID(), Instant.now())));
        when(repos.assessments.countReportableByStudentAndPeriod(any(), any(), any(), any())).thenReturn(1L);
        when(repos.sessions.countReportableByStudentAndPeriod(any(), any(), any(), any())).thenReturn(2L);
        when(repos.reports.saveAndFlush(any(ReportRecord.class))).thenAnswer(invocation -> invocation.getArgument(0));
    }
    private ReportService service(Repos repos, StudentAccessPolicy access, ReportRenderer renderer,
                                  DocumentStorage storage, ApplicationEventPublisher events) {
        return service(repos, access, renderer, storage, events, mock(AuditRecorder.class));
    }
    private ReportService service(Repos repos, StudentAccessPolicy access, ReportRenderer renderer,
                                  DocumentStorage storage, ApplicationEventPublisher events, AuditRecorder audit) {
        when(access.requireProfessional(any())).thenReturn(Role.PSYCHOLOGIST);
        var assessment = repos.assessments; var session = repos.sessions;
        var moduleRegistry = new ReportModuleFactoryRegistry(List.of(
                new PsychologistModuleFactory(assessment, session),
                new PsychopedagogueModuleFactory(assessment, session),
                new SupportTeacherModuleFactory(assessment, session),
                new InstitutionalModuleFactory(assessment, session)));
        var creatorRegistry = new ReportCreatorRegistry(List.of(new PsychologicalReportCreator(),
                new PsychopedagogicalReportCreator(), new SupportTeacherReportCreator(), new InstitutionalReportCreator()));
        var calendar = new md.eduincluziv.report.config.ReportCalendarProperties();
        var periodRegistry = new ReportPeriodStrategyRegistry(List.of(new WeeklyReportPeriodStrategy(calendar),
                new MonthlyReportPeriodStrategy(calendar), new SemesterReportPeriodStrategy(calendar),
                new AnnualReportPeriodStrategy(calendar)));
        return new ReportService(repos.reports, repos.studentRepository, access, periodRegistry, moduleRegistry,
                creatorRegistry, renderer, storage, audit, Clock.systemUTC(), events);
    }
    private Repos repositories() {
        return new Repos(mock(ReportRepository.class), mock(StudentRepository.class),
                mock(AssessmentRepository.class), mock(ProfessionalSessionRepository.class));
    }
    private AuthenticatedUser actor(Role role) {
        return new AuthenticatedUser(UUID.randomUUID(), "professional@example.org", "Professional", "hash", role);
    }
    private CreateReportRequest request(ReportType type) {
        return new CreateReportRequest(type, ReportPeriod.MONTHLY, LocalDate.of(2024, 2, 29), UUID.randomUUID());
    }
    private record Repos(ReportRepository reports, StudentRepository studentRepository,
                         AssessmentRepository assessments, ProfessionalSessionRepository sessions) { }
}
