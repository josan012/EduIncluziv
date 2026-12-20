package md.eduincluziv.student.api;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import md.eduincluziv.student.entity.Student;

public interface IllegalStudentPersistenceApiFixture {
    Optional<Student> find(UUID studentId);

    List<List<Student>> nestedStudents();

    record StudentSummary(UUID id, String displayName) {
    }
}
