package md.eduincluziv.educationplan.domain;

public interface EducationPlanState {

    EducationPlanStatus status();

    default boolean allowsDraftEdits() { return false; }

    default boolean allowsProgress() { return false; }

    default EducationPlanStatus submitForApproval() { throw invalidTransition(); }

    default EducationPlanStatus approve() { throw invalidTransition(); }

    default EducationPlanStatus returnForRevision() { throw invalidTransition(); }

    default EducationPlanStatus complete() { throw invalidTransition(); }

    default EducationPlanStatus archive() { throw invalidTransition(); }

    private IllegalStateException invalidTransition() {
        return new IllegalStateException("The lifecycle operation is not valid in the current plan state.");
    }
}
