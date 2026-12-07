package md.eduincluziv.educationplan.domain;

import org.springframework.stereotype.Component;

@Component
public final class ActivePlanState implements EducationPlanState {
    @Override public EducationPlanStatus status() { return EducationPlanStatus.ACTIVE; }
    @Override public boolean allowsProgress() { return true; }
    @Override public EducationPlanStatus complete() { return EducationPlanStatus.COMPLETED; }
}
