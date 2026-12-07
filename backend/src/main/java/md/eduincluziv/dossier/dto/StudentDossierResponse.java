package md.eduincluziv.dossier.dto;

import java.util.List;
import md.eduincluziv.assessment.dto.AssessmentResponse;
import md.eduincluziv.document.dto.DocumentMetadataResponse;
import md.eduincluziv.student.dto.StudentResponse;
import md.eduincluziv.educationplan.dto.EducationPlanResponse;
import md.eduincluziv.session.dto.ProfessionalSessionResponse;

public record StudentDossierResponse(StudentResponse student,
                                     DossierSection<AssessmentResponse> assessments,
                                     DossierSection<ProfessionalSessionResponse> sessions,
                                     DossierSection<EducationPlanResponse> educationPlans,
                                     DossierSection<DocumentMetadataResponse> documents,
                                     List<DossierActivityItem> activity) {
    public StudentDossierResponse { activity = List.copyOf(activity); }
}
