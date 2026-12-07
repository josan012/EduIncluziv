package md.eduincluziv.educationplan.mapper;

import md.eduincluziv.educationplan.dto.EducationPlanResponse;
import md.eduincluziv.educationplan.entity.EducationPlan;
import org.springframework.stereotype.Component;

@Component
public class EducationPlanMapper {
    public EducationPlanResponse toResponse(EducationPlan plan) {
        return new EducationPlanResponse(plan.getId(), plan.getStudent().getId(),
                plan.getResponsibleSpecialistId(), plan.getPlanType(), plan.getTitle(), plan.getDescription(),
                plan.getAcademicYear(), plan.getStartDate(), plan.getEndDate(), plan.getStatus(),
                plan.getCreatedAt(), plan.getUpdatedAt(), plan.getVersion());
    }
}
