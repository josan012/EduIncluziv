package md.eduincluziv.educationplan.domain;

import org.springframework.stereotype.Component;

@Component
public final class CompletedPlanState implements EducationPlanState {
    @Override public EducationPlanStatus status() { return EducationPlanStatus.COMPLETED; }
    @Override public EducationPlanStatus archive() { return EducationPlanStatus.ARCHIVED; }
}
