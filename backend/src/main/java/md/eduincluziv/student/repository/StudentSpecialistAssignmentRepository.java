package md.eduincluziv.student.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.Collection;
import java.util.Set;
import md.eduincluziv.student.entity.StudentSpecialistAssignment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface StudentSpecialistAssignmentRepository extends JpaRepository<StudentSpecialistAssignment, UUID> {

    @Query("select (count(assignment) > 0) from StudentSpecialistAssignment assignment "
            + "where assignment.student.id = :studentId and assignment.specialistUserId = :userId "
            + "and assignment.revokedAt is null")
    boolean hasActiveAssignment(@Param("studentId") UUID studentId, @Param("userId") UUID userId);

    @Query("select distinct assignment.student.id from StudentSpecialistAssignment assignment "
            + "where assignment.specialistUserId = :userId and assignment.revokedAt is null "
            + "and assignment.student.archivedAt is null and assignment.student.id in :studentIds")
    Set<UUID> findActiveAssignedStudentIds(
            @Param("userId") UUID userId, @Param("studentIds") Collection<UUID> studentIds);

    @Query("select distinct assignment.student.id from StudentSpecialistAssignment assignment "
            + "where assignment.specialistUserId = :userId and assignment.revokedAt is null "
            + "and assignment.student.id in :studentIds")
    Set<UUID> findActiveAssignmentStudentIds(
            @Param("userId") UUID userId, @Param("studentIds") Collection<UUID> studentIds);

    @Query("select assignment from StudentSpecialistAssignment assignment "
            + "where assignment.student.id = :studentId order by assignment.assignedAt desc")
    List<StudentSpecialistAssignment> findHistoryByStudentId(@Param("studentId") UUID studentId);

    @Query("select assignment from StudentSpecialistAssignment assignment "
            + "where assignment.id = :assignmentId and assignment.student.id = :studentId "
            + "and assignment.revokedAt is null")
    Optional<StudentSpecialistAssignment> findActiveByIds(
            @Param("studentId") UUID studentId, @Param("assignmentId") UUID assignmentId);

}
