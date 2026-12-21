package md.eduincluziv.student.repository;

import java.util.Optional;
import java.util.UUID;
import md.eduincluziv.student.domain.StudentStatus;
import md.eduincluziv.student.entity.Student;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;
import java.util.List;

public interface StudentRepository extends JpaRepository<Student, UUID> {

    boolean existsByRegistrationCodeIgnoreCase(String registrationCode);

    @Query(value = """
            select student from Student student
            where (:includeArchived = true or student.archivedAt is null)
              and (:status is null or student.status = :status)
              and (:classId is null or student.schoolClass.id = :classId)
              and (:query is null or lower(concat(student.firstName, ' ', student.lastName)) like :query escape '!'
                   or lower(student.registrationCode) like :query escape '!')
              and exists (
                  select assignment.id from StudentSpecialistAssignment assignment
                  where assignment.student = student
                    and assignment.specialistUserId = :specialistUserId
                    and assignment.revokedAt is null
              )
            """,
            countQuery = """
            select count(student) from Student student
            where (:includeArchived = true or student.archivedAt is null)
              and (:status is null or student.status = :status)
              and (:classId is null or student.schoolClass.id = :classId)
              and (:query is null or lower(concat(student.firstName, ' ', student.lastName)) like :query escape '!'
                   or lower(student.registrationCode) like :query escape '!')
              and exists (
                  select assignment.id from StudentSpecialistAssignment assignment
                  where assignment.student = student
                    and assignment.specialistUserId = :specialistUserId
                    and assignment.revokedAt is null
              )
            """)
    @EntityGraph(attributePaths = "schoolClass")
    Page<Student> findAssignedStudents(
            @Param("specialistUserId") UUID specialistUserId,
            @Param("query") String query,
            @Param("status") StudentStatus status,
            @Param("classId") UUID classId,
            @Param("includeArchived") boolean includeArchived,
            Pageable pageable);

    @Query(value = """
            select student from Student student
            where (:includeArchived = true or student.archivedAt is null)
              and (:status is null or student.status = :status)
              and (:classId is null or student.schoolClass.id = :classId)
              and (:query is null or lower(concat(student.firstName, ' ', student.lastName)) like :query escape '!'
                   or lower(student.registrationCode) like :query escape '!')
            """,
            countQuery = """
            select count(student) from Student student
            where (:includeArchived = true or student.archivedAt is null)
              and (:status is null or student.status = :status)
              and (:classId is null or student.schoolClass.id = :classId)
              and (:query is null or lower(concat(student.firstName, ' ', student.lastName)) like :query escape '!'
                   or lower(student.registrationCode) like :query escape '!')
            """)
    @EntityGraph(attributePaths = "schoolClass")
    Page<Student> findAllVisibleStudents(
            @Param("query") String query,
            @Param("status") StudentStatus status,
            @Param("classId") UUID classId,
            @Param("includeArchived") boolean includeArchived,
            Pageable pageable);

    Optional<Student> findByIdAndArchivedAtIsNull(UUID id);

    @Lock(LockModeType.PESSIMISTIC_READ)
    @Query("select student from Student student where student.id in :studentIds order by student.id")
    List<Student> findForAccess(@Param("studentIds") List<UUID> studentIds);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select student from Student student where student.id = :studentId")
    Optional<Student> findForAssignmentChange(@Param("studentId") UUID studentId);

    List<Student> findAllByArchivedAtIsNullOrderByLastNameAscFirstNameAsc();

    @Query("select student.status as status, count(student.id) as count from Student student "
            + "where student.archivedAt is null and exists (select assignment.id "
            + "from StudentSpecialistAssignment assignment where assignment.student = student "
            + "and assignment.specialistUserId = :specialistId and assignment.revokedAt is null) "
            + "group by student.status")
    List<StudentStatusCountProjection> countActiveAssignedByStatus(@Param("specialistId") UUID specialistId);

    @Query("select student.status as status, count(student.id) as count from Student student "
            + "where student.archivedAt is null group by student.status")
    List<StudentStatusCountProjection> countActiveByStatus();
}
