package md.eduincluziv.student.controller;

import md.eduincluziv.student.repository.StudentRepository;
import md.eduincluziv.student.service.StudentService;
import org.springframework.web.bind.annotation.RestController;

@RestController
public final class IllegalControllerRepositoryFixture {
    private final StudentRepository repository;
    private final StudentService students;

    public IllegalControllerRepositoryFixture(StudentRepository repository, StudentService students) {
        this.repository = repository;
        this.students = students;
    }

    public long count() {
        return repository.count();
    }

    public StudentService applicationService() {
        return students;
    }
}
