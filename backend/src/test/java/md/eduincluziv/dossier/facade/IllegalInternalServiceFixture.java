package md.eduincluziv.dossier.facade;

import md.eduincluziv.student.service.StudentService;

public final class IllegalInternalServiceFixture {
    private final StudentService students;

    public IllegalInternalServiceFixture(StudentService students) {
        this.students = students;
    }

    public StudentService delegate() {
        return students;
    }
}
