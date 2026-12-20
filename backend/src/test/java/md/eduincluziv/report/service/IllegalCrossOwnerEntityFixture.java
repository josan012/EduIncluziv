package md.eduincluziv.report.service;

import md.eduincluziv.student.entity.Student;

public final class IllegalCrossOwnerEntityFixture {
    private final Student student;

    public IllegalCrossOwnerEntityFixture(Student student) {
        this.student = student;
    }

    public Student student() {
        return student;
    }
}
