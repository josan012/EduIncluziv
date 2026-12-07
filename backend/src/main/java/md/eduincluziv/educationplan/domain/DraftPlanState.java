package md.eduincluziv.educationplan.domain;

import org.springframework.stereotype.Component;

@Component
public final class DraftPlanState implements EducationPlanState {
    @Override public EducationPlanStatus status() { return EducationPlanStatus.DRAFT; }
    @Override public boolean allowsDraftEdits() { return true; }
    @Override public EducationPlanStatus submitForApproval() { return EducationPlanStatus.PENDING_APPROVAL; }
}
