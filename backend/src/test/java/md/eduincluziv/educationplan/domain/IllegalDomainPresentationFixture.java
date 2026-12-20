package md.eduincluziv.educationplan.domain;

import md.eduincluziv.educationplan.controller.EducationPlanController;

public final class IllegalDomainPresentationFixture {
    private final EducationPlanController controller;

    public IllegalDomainPresentationFixture(EducationPlanController controller) {
        this.controller = controller;
    }

    public EducationPlanController controller() {
        return controller;
    }
}
