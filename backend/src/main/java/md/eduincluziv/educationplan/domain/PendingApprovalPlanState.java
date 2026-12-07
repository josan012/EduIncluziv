package md.eduincluziv.educationplan.domain;

import org.springframework.stereotype.Component;

@Component
public final class PendingApprovalPlanState implements EducationPlanState {
    @Override public EducationPlanStatus status() { return EducationPlanStatus.PENDING_APPROVAL; }
    @Override public EducationPlanStatus approve() { return EducationPlanStatus.ACTIVE; }
    @Override public EducationPlanStatus returnForRevision() { return EducationPlanStatus.DRAFT; }
}
