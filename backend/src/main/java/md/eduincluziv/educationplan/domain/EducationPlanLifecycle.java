package md.eduincluziv.educationplan.domain;

/** State context backed by the persisted lifecycle identifier. */
public final class EducationPlanLifecycle {
    private final EducationPlanStateResolver states;
    private EducationPlanStatus status;

    public EducationPlanLifecycle(EducationPlanStatus persistedStatus, EducationPlanStateResolver states) {
        this.status = persistedStatus;
        this.states = states;
        states.resolve(persistedStatus);
    }

    public EducationPlanStatus status() { return status; }

    public boolean allowsDraftEdits() { return states.resolve(status).allowsDraftEdits(); }

    public boolean allowsProgress() { return states.resolve(status).allowsProgress(); }

    public EducationPlanStatus apply(PlanTransitionAction action) {
        EducationPlanState current = states.resolve(status);
        EducationPlanStatus next = switch (action) {
            case SUBMIT_FOR_APPROVAL -> current.submitForApproval();
            case APPROVE -> current.approve();
            case RETURN_FOR_REVISION -> current.returnForRevision();
            case COMPLETE -> current.complete();
            case ARCHIVE -> current.archive();
        };
        states.resolve(next);
        status = next;
        return status;
    }
}
