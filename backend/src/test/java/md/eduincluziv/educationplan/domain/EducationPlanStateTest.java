package md.eduincluziv.educationplan.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.junit.jupiter.api.Test;

class EducationPlanStateTest {
    private final EducationPlanStateResolver states = new EducationPlanStateResolver(List.of(
            new DraftPlanState(), new PendingApprovalPlanState(), new ActivePlanState(),
            new CompletedPlanState(), new ArchivedPlanState()));

    @Test
    void supportsApprovedLifecycleTransitionsAsStateBehavior() {
        assertThat(states.resolve(EducationPlanStatus.DRAFT).allowsDraftEdits()).isTrue();
        assertThat(states.resolve(EducationPlanStatus.DRAFT).submitForApproval())
                .isEqualTo(EducationPlanStatus.PENDING_APPROVAL);
        assertThat(states.resolve(EducationPlanStatus.PENDING_APPROVAL).approve())
                .isEqualTo(EducationPlanStatus.ACTIVE);
        assertThat(states.resolve(EducationPlanStatus.PENDING_APPROVAL).returnForRevision())
                .isEqualTo(EducationPlanStatus.DRAFT);
        assertThat(states.resolve(EducationPlanStatus.ACTIVE).allowsProgress()).isTrue();
        assertThat(states.resolve(EducationPlanStatus.ACTIVE).complete()).isEqualTo(EducationPlanStatus.COMPLETED);
        assertThat(states.resolve(EducationPlanStatus.COMPLETED).archive()).isEqualTo(EducationPlanStatus.ARCHIVED);
    }

    @Test
    void rejectsInvalidTransitionsAndKeepsArchivedPlansReadOnly() {
        assertThatThrownBy(() -> states.resolve(EducationPlanStatus.DRAFT).complete())
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> states.resolve(EducationPlanStatus.ACTIVE).approve())
                .isInstanceOf(IllegalStateException.class);
        assertThat(states.resolve(EducationPlanStatus.ARCHIVED).allowsDraftEdits()).isFalse();
        assertThat(states.resolve(EducationPlanStatus.ARCHIVED).allowsProgress()).isFalse();
        assertThatThrownBy(() -> states.resolve(EducationPlanStatus.ARCHIVED).archive())
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void lifecycleContextRestoresPersistedStateAndDelegatesTransitions() {
        EducationPlanLifecycle lifecycle = new EducationPlanLifecycle(EducationPlanStatus.DRAFT, states);
        assertThat(lifecycle.apply(PlanTransitionAction.SUBMIT_FOR_APPROVAL))
                .isEqualTo(EducationPlanStatus.PENDING_APPROVAL);
        assertThat(lifecycle.apply(PlanTransitionAction.APPROVE)).isEqualTo(EducationPlanStatus.ACTIVE);
        assertThat(lifecycle.allowsProgress()).isTrue();
        assertThat(lifecycle.apply(PlanTransitionAction.COMPLETE)).isEqualTo(EducationPlanStatus.COMPLETED);
        assertThat(lifecycle.apply(PlanTransitionAction.ARCHIVE)).isEqualTo(EducationPlanStatus.ARCHIVED);
        assertThat(new EducationPlanLifecycle(lifecycle.status(), states).allowsDraftEdits()).isFalse();
    }

    @Test
    void rejectedLifecycleOperationDoesNotChangeContextState() {
        EducationPlanLifecycle lifecycle = new EducationPlanLifecycle(EducationPlanStatus.ARCHIVED, states);
        assertThatThrownBy(() -> lifecycle.apply(PlanTransitionAction.COMPLETE))
                .isInstanceOf(IllegalStateException.class);
        assertThat(lifecycle.status()).isEqualTo(EducationPlanStatus.ARCHIVED);
    }
}
