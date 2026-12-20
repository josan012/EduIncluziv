package md.eduincluziv.educationplan.domain;

import md.eduincluziv.educationplan.repository.EducationPlanRepository;

public final class IllegalDomainPersistenceFixture {
    private final EducationPlanRepository repository;

    public IllegalDomainPersistenceFixture(EducationPlanRepository repository) {
        this.repository = repository;
    }

    public EducationPlanRepository repository() {
        return repository;
    }
}
