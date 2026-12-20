package md.eduincluziv.notification.service;

import md.eduincluziv.student.repository.StudentRepository;

public final class IllegalCrossOwnerRepositoryFixture {
    private final StudentRepository students;

    public IllegalCrossOwnerRepositoryFixture(StudentRepository students) {
        this.students = students;
    }

    public StudentRepository repository() {
        return students;
    }
}
