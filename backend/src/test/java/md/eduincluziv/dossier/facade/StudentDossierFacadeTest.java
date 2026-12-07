package md.eduincluziv.dossier.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import md.eduincluziv.assessment.service.AssessmentService;
import md.eduincluziv.document.service.DocumentService;
import md.eduincluziv.educationplan.service.EducationPlanService;
import md.eduincluziv.security.AuthenticatedUser;
import md.eduincluziv.session.service.ProfessionalSessionService;
import md.eduincluziv.student.dto.StudentResponse;
import md.eduincluziv.student.service.StudentService;
import md.eduincluziv.user.domain.Role;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;

class StudentDossierFacadeTest {
    @Test
    void invokesAuthorizedChildContractsWithBoundedSections() {
        StudentService students = org.mockito.Mockito.mock(StudentService.class);
        AssessmentService assessments = org.mockito.Mockito.mock(AssessmentService.class);
        ProfessionalSessionService sessions = org.mockito.Mockito.mock(ProfessionalSessionService.class);
        EducationPlanService plans = org.mockito.Mockito.mock(EducationPlanService.class);
        DocumentService documents = org.mockito.Mockito.mock(DocumentService.class);
        StudentDossierFacade facade = new StudentDossierFacade(students, assessments, sessions, plans, documents);
        UUID studentId = UUID.randomUUID();
        AuthenticatedUser actor = new AuthenticatedUser(UUID.randomUUID(), "assigned@example.org", "Assigned", "hash",
                Role.PSYCHOLOGIST);
        when(students.findById(actor, studentId)).thenReturn(new StudentResponse(studentId, "TEST-1", "Fictional",
                "Student", java.time.LocalDate.of(2014, 1, 1), md.eduincluziv.student.domain.StudentStatus.CES,
                null, null, null, null, Instant.now(), Instant.now(), true));
        Page<md.eduincluziv.assessment.dto.AssessmentResponse> assessmentPage =
                new PageImpl<>(List.of(), PageRequest.of(2, 10), 0);
        Page<md.eduincluziv.session.dto.ProfessionalSessionResponse> sessionPage =
                new PageImpl<>(List.of(), PageRequest.of(2, 10), 0);
        Page<md.eduincluziv.educationplan.dto.EducationPlanResponse> planPage =
                new PageImpl<>(List.of(), PageRequest.of(2, 10), 0);
        Page<md.eduincluziv.document.dto.DocumentMetadataResponse> documentPage =
                new PageImpl<>(List.of(), PageRequest.of(2, 10), 0);
        when(assessments.findHistory(actor, studentId, null, null, null, false, 2, 10)).thenReturn(assessmentPage);
        when(sessions.findStudentHistory(actor, studentId, 2, 10)).thenReturn(sessionPage);
        when(plans.list(actor, studentId, null, null, 2, 10)).thenReturn(planPage);
        when(documents.listForStudent(actor, studentId, 2, 10)).thenReturn(documentPage);

        var response = facade.get(actor, studentId, 2);

        assertThat(response.assessments().size()).isEqualTo(10);
        assertThat(response.sessions().size()).isEqualTo(10);
        assertThat(response.educationPlans().size()).isEqualTo(10);
        assertThat(response.documents().size()).isEqualTo(10);
        assertThat(response.activity()).isEmpty();
        verify(students).findById(actor, studentId);
        verify(assessments).findHistory(actor, studentId, null, null, null, false, 2, 10);
        verify(sessions).findStudentHistory(actor, studentId, 2, 10);
        verify(plans).list(actor, studentId, null, null, 2, 10);
        verify(documents).listForStudent(actor, studentId, 2, 10);
    }
}
