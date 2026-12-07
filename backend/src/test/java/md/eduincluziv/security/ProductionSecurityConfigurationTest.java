package md.eduincluziv.security;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.boot.test.mock.mockito.MockBean;
import md.eduincluziv.audit.repository.AuditEventRepository;
import md.eduincluziv.auth.repository.AuthActionTokenRepository;
import md.eduincluziv.auth.repository.MfaCredentialRepository;
import md.eduincluziv.auth.repository.MfaRecoveryCodeRepository;
import md.eduincluziv.user.repository.UserAccountRepository;
import md.eduincluziv.notification.EmailGateway;
import md.eduincluziv.student.repository.SchoolClassRepository;
import md.eduincluziv.student.repository.StudentRepository;
import md.eduincluziv.student.repository.StudentSpecialistAssignmentRepository;
import md.eduincluziv.assessment.repository.AssessmentRepository;
import md.eduincluziv.session.repository.ProfessionalSessionRepository;
import md.eduincluziv.session.repository.SessionParticipantRepository;
import org.springframework.session.FindByIndexNameSessionRepository;
import org.springframework.session.Session;
import md.eduincluziv.appointment.repository.AppointmentRepository;
import md.eduincluziv.appointment.infrastructure.PostgresAppointmentConflictLock;
import md.eduincluziv.appointment.service.AppointmentService;
import md.eduincluziv.educationplan.service.EducationPlanService;
import md.eduincluziv.educationplan.repository.EducationPlanRepository;
import md.eduincluziv.educationplan.repository.ObjectiveRepository;
import md.eduincluziv.educationplan.repository.ProgressEntryRepository;
import md.eduincluziv.document.repository.DocumentRepository;
import md.eduincluziv.document.service.DocumentService;
import md.eduincluziv.document.service.DocumentReconciliationService;
import md.eduincluziv.report.repository.ReportRepository;
import md.eduincluziv.report.service.ReportService;
import md.eduincluziv.dossier.facade.StudentDossierFacade;
import md.eduincluziv.dashboard.service.DashboardService;
import md.eduincluziv.blog.service.BlogPostService;
import md.eduincluziv.blog.repository.BlogAttachmentRepository;
import md.eduincluziv.blog.repository.BlogPostRepository;
import md.eduincluziv.blog.service.BlogAttachmentService;
import md.eduincluziv.regulation.repository.RegulationRepository;
import md.eduincluziv.regulation.service.RegulationService;
import md.eduincluziv.notification.repository.NotificationRepository;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK, properties = {
        "spring.autoconfigure.exclude=org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration,org.springframework.boot.autoconfigure.orm.jpa.HibernateJpaAutoConfiguration",
        "DATABASE_USERNAME=test",
        "DATABASE_PASSWORD=test",
        "management.health.mail.enabled=false",
        "SESSION_COOKIE_SECURE=true",
        "debug=false",
        "app.security.allowed-origins=https://frontend.example.test",
        "INITIAL_ADMIN_EMAIL=",
        "INITIAL_ADMIN_PASSWORD="
})
@AutoConfigureMockMvc
@ActiveProfiles("prod")
class ProductionSecurityConfigurationTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean private AuditEventRepository auditEvents;
    @MockBean private AuthActionTokenRepository actionTokens;
    @MockBean private MfaCredentialRepository mfaCredentials;
    @MockBean private MfaRecoveryCodeRepository recoveryCodes;
    @MockBean private UserAccountRepository users;
    @MockBean private FindByIndexNameSessionRepository<Session> sessions;
    @MockBean private EmailGateway emailGateway;
    @MockBean private StudentRepository students;
    @MockBean private SchoolClassRepository schoolClasses;
    @MockBean private StudentSpecialistAssignmentRepository assignments;
    @MockBean private AssessmentRepository assessments;
    @MockBean private ProfessionalSessionRepository professionalSessions;
    @MockBean private SessionParticipantRepository sessionParticipants;
    @MockBean private AppointmentRepository appointments;
    @MockBean private PostgresAppointmentConflictLock appointmentConflictLock;
    @MockBean private AppointmentService appointmentService;
    @MockBean private EducationPlanRepository educationPlans;
    @MockBean private ObjectiveRepository objectives;
    @MockBean private ProgressEntryRepository progressEntries;
    @MockBean private EducationPlanService educationPlanService;
    @MockBean private DocumentRepository documents;
    @MockBean private DocumentService documentService;
    @MockBean private DocumentReconciliationService documentReconciliationService;
    @MockBean private StudentDossierFacade studentDossierFacade;
    @MockBean private ReportRepository reports;
    @MockBean private ReportService reportService;
    @MockBean private DashboardService dashboardService;
    @MockBean private BlogPostService blogPostService;
    @MockBean private BlogAttachmentRepository blogAttachmentRepository;
    @MockBean private BlogPostRepository blogPostRepository;
    @MockBean private BlogAttachmentService blogAttachmentService;
    @MockBean private RegulationRepository regulationRepository;
    @MockBean private RegulationService regulationService;
    @MockBean private NotificationRepository notificationRepository;

    @Test
    void exposesHealthOnlyAndDeniesApiAndOpenApiRoutes() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/v1/not-yet-implemented"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/v1/auth/csrf"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty());

        mockMvc.perform(get("/api/v1/students"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/v1/documents/" + java.util.UUID.randomUUID() + "/metadata"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/students/" + java.util.UUID.randomUUID() + "/dossier"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/v1/students")
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors
                                .user("unassigned").roles("NO_ROLE")))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/assessments"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/appointments/daily").param("date", "2026-03-01"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/appointments/daily").param("date", "2026-03-01")
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors
                                .user("unassigned").roles("NO_ROLE")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/education-plans"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/education-plans")
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors
                                .user("unassigned").roles("NO_ROLE")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/documents/" + java.util.UUID.randomUUID() + "/metadata")
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors
                                .user("unassigned").roles("NO_ROLE")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/students/" + java.util.UUID.randomUUID() + "/dossier")
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors
                                .user("unassigned").roles("NO_ROLE")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/students/" + java.util.UUID.randomUUID() + "/dossier")
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors
                                .user("administrator").roles("ADMIN")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/documents/" + java.util.UUID.randomUUID() + "/metadata")
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors
                                .user("administrator").roles("ADMIN")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/education-plans")
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors
                                .user("administrator").roles("ADMIN")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/appointments/daily").param("date", "2026-03-01")
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors
                                .user("administrator").roles("ADMIN")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/assessments")
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors
                                .user("unassigned").roles("NO_ROLE")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/sessions/statistics")
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors
                                .user("administrator").roles("ADMIN")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/reports").param("studentId", java.util.UUID.randomUUID().toString()))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/reports").param("studentId", java.util.UUID.randomUUID().toString())
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors
                                .user("unassigned").roles("NO_ROLE")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/dashboard")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/dashboard")
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors
                                .user("unassigned").roles("NO_ROLE")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/reports").param("studentId", java.util.UUID.randomUUID().toString())
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors
                                .user("administrator").roles("ADMIN")))
                .andExpect(status().isForbidden());
    }
}
