package md.eduincluziv.assessment.repository;

import java.util.List;
import md.eduincluziv.assessment.entity.Assessment;
import org.springframework.data.jpa.repository.Query;

public interface IllegalCrossOwnerQueryFixture {
    @Query("select assessment from Assessment assessment where exists "
            + "(select assignment.id from StudentSpecialistAssignment assignment "
            + "where assignment.student = assessment.student)")
    List<Assessment> findWithStudentAssignment();

    @Query(value = "select assignment_id from public.student_specialist_assignments", nativeQuery = true)
    List<Object[]> findNativeStudentAssignments();
}
