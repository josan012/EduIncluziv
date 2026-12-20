package md.eduincluziv.student.api;

import java.util.List;
import java.util.UUID;

public interface ValidStudentQueryFixture {
    List<StudentSummary> find(UUID studentId);

    record StudentSummary(UUID id, String displayName) {
    }
}
