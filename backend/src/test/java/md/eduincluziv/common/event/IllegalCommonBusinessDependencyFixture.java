package md.eduincluziv.common.event;

import md.eduincluziv.student.repository.StudentRepository;

public final class IllegalCommonBusinessDependencyFixture {
    private final StudentRepository students;

    public IllegalCommonBusinessDependencyFixture(StudentRepository students) {
        this.students = students;
    }

    public StudentRepository repository() {
        return students;
    }
}
