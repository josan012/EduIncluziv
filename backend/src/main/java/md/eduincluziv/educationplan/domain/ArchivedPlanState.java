package md.eduincluziv.educationplan.domain;

import org.springframework.stereotype.Component;

@Component
public final class ArchivedPlanState implements EducationPlanState {
    @Override public EducationPlanStatus status() { return EducationPlanStatus.ARCHIVED; }
}
