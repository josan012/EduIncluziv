package md.eduincluziv.assessment.mapper;

import md.eduincluziv.assessment.dto.AssessmentResponse;
import md.eduincluziv.assessment.entity.Assessment;
import org.springframework.stereotype.Component;

@Component
public class AssessmentMapper {

    public AssessmentResponse toResponse(Assessment assessment) {
        return new AssessmentResponse(assessment.getId(), assessment.getStudent().getId(),
                assessment.getResponsibleSpecialistId(), assessment.getAssessmentType(), assessment.getAssessmentDate(),
                assessment.getResults(), assessment.getProfessionalObservations(), assessment.getRecommendations(),
                assessment.getPreviousAssessment() == null ? null : assessment.getPreviousAssessment().getId(),
                assessment.getNextAssessmentDate(), assessment.getArchivedAt(), assessment.getCreatedAt(),
                assessment.getUpdatedAt(), assessment.getVersion());
    }
}
