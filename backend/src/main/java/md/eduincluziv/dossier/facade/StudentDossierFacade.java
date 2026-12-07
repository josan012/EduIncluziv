package md.eduincluziv.dossier.facade;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import md.eduincluziv.assessment.dto.AssessmentResponse;
import md.eduincluziv.assessment.service.AssessmentService;
import md.eduincluziv.common.exception.ApiException;
import md.eduincluziv.document.dto.DocumentMetadataResponse;
import md.eduincluziv.document.service.DocumentService;
import md.eduincluziv.educationplan.dto.EducationPlanResponse;
import md.eduincluziv.educationplan.service.EducationPlanService;
import md.eduincluziv.security.AuthenticatedUser;
import md.eduincluziv.session.dto.ProfessionalSessionResponse;
import md.eduincluziv.session.service.ProfessionalSessionService;
import md.eduincluziv.student.dto.StudentResponse;
import md.eduincluziv.student.service.StudentService;
import md.eduincluziv.dossier.dto.DossierActivityItem;
import md.eduincluziv.dossier.dto.DossierSection;
import md.eduincluziv.dossier.dto.StudentDossierResponse;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

@Component
public final class StudentDossierFacade {
    private static final int DOSSIER_SECTION_SIZE = 10;
    private static final int ACTIVITY_LIMIT = 40;
    private final StudentService students;
    private final AssessmentService assessments;
    private final ProfessionalSessionService sessions;
    private final EducationPlanService plans;
    private final DocumentService documents;

    public StudentDossierFacade(StudentService students, AssessmentService assessments,
                                ProfessionalSessionService sessions, EducationPlanService plans,
                                DocumentService documents) {
        this.students = students;
        this.assessments = assessments;
        this.sessions = sessions;
        this.plans = plans;
        this.documents = documents;
    }

    public StudentDossierResponse get(AuthenticatedUser actor, java.util.UUID studentId, int page) {
        if (page < 0) throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_PAGE", "Pagination values are invalid.");
        StudentResponse student = students.findById(actor, studentId);
        DossierSection<AssessmentResponse> assessmentSection = section(
                assessments.findHistory(actor, studentId, null, null, null, false, page, DOSSIER_SECTION_SIZE), page);
        DossierSection<ProfessionalSessionResponse> sessionSection = section(
                sessions.findStudentHistory(actor, studentId, page, DOSSIER_SECTION_SIZE), page);
        DossierSection<EducationPlanResponse> planSection = section(
                plans.list(actor, studentId, null, null, page, DOSSIER_SECTION_SIZE), page);
        DossierSection<DocumentMetadataResponse> documentSection = section(
                documents.listForStudent(actor, studentId, page, DOSSIER_SECTION_SIZE), page);
        return new StudentDossierResponse(student, assessmentSection, sessionSection, planSection, documentSection,
                activity(assessmentSection.items(), sessionSection.items(), planSection.items(), documentSection.items()));
    }

    private <T> DossierSection<T> section(Page<T> page, int requestedPage) {
        return new DossierSection<>(page.getContent(), requestedPage, DOSSIER_SECTION_SIZE,
                page.getTotalElements(), page.hasNext());
    }

    private List<DossierActivityItem> activity(List<AssessmentResponse> assessmentItems,
            List<ProfessionalSessionResponse> sessionItems, List<EducationPlanResponse> planItems,
            List<DocumentMetadataResponse> documentItems) {
        List<DossierActivityItem> items = new ArrayList<>();
        assessmentItems.forEach(item -> items.add(new DossierActivityItem(item.assessmentDate(), "ASSESSMENT", item.id())));
        sessionItems.forEach(item -> items.add(new DossierActivityItem(item.sessionDate(), "SESSION", item.id())));
        planItems.forEach(item -> items.add(new DossierActivityItem(item.startDate(), "EDUCATION_PLAN", item.id())));
        documentItems.forEach(item -> items.add(new DossierActivityItem(
                item.createdAt().atZone(java.time.ZoneOffset.UTC).toLocalDate(), "DOCUMENT", item.id())));
        return items.stream().sorted(Comparator.comparing(DossierActivityItem::date).reversed()
                        .thenComparing(DossierActivityItem::resourceId))
                .limit(ACTIVITY_LIMIT).toList();
    }
}
