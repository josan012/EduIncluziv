package md.eduincluziv.assessment.repository;

import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import java.util.List;
import md.eduincluziv.assessment.domain.AssessmentType;
import md.eduincluziv.assessment.entity.Assessment;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;

public interface AssessmentRepository extends JpaRepository<Assessment, UUID> {

    @Query("select count(a) from Assessment a where a.student.id = :studentId and a.archivedAt is null "
            + "and a.assessmentDate between :fromDate and :toDate and exists (select assignment.id "
            + "from StudentSpecialistAssignment assignment where assignment.student = a.student "
            + "and assignment.specialistUserId = :specialistId and assignment.revokedAt is null)")
    long countReportableByStudentAndPeriod(@Param("studentId") UUID studentId, @Param("specialistId") UUID specialistId,
            @Param("fromDate") LocalDate fromDate, @Param("toDate") LocalDate toDate);

    @Query("select new md.eduincluziv.assessment.repository.ReportAssessmentCount(a.student.id, count(a)) "
            + "from Assessment a where a.student.id in :studentIds and a.archivedAt is null "
            + "and a.assessmentDate between :fromDate and :toDate group by a.student.id")
    List<ReportAssessmentCount> countForStudentsAndPeriod(@Param("studentIds") List<UUID> studentIds,
            @Param("fromDate") LocalDate fromDate, @Param("toDate") LocalDate toDate);

    @Query(value = """
            select assessment from Assessment assessment
            where assessment.student.id = coalesce(:studentId, assessment.student.id)
              and assessment.assessmentType = coalesce(:assessmentType, assessment.assessmentType)
              and assessment.assessmentDate >= coalesce(:fromDate, assessment.assessmentDate)
              and assessment.assessmentDate <= coalesce(:toDate, assessment.assessmentDate)
              and (:includeArchived = true or assessment.archivedAt is null)
              and exists (
                  select assignment.id from StudentSpecialistAssignment assignment
                  where assignment.student = assessment.student
                    and assignment.specialistUserId = :specialistId
                    and assignment.revokedAt is null
              )
            """,
            countQuery = """
            select count(assessment) from Assessment assessment
            where assessment.student.id = coalesce(:studentId, assessment.student.id)
              and assessment.assessmentType = coalesce(:assessmentType, assessment.assessmentType)
              and assessment.assessmentDate >= coalesce(:fromDate, assessment.assessmentDate)
              and assessment.assessmentDate <= coalesce(:toDate, assessment.assessmentDate)
              and (:includeArchived = true or assessment.archivedAt is null)
              and exists (
                  select assignment.id from StudentSpecialistAssignment assignment
                  where assignment.student = assessment.student
                    and assignment.specialistUserId = :specialistId
                    and assignment.revokedAt is null
              )
            """)
    Page<Assessment> findAuthorizedHistory(
            @Param("specialistId") UUID specialistId,
            @Param("studentId") UUID studentId,
            @Param("assessmentType") AssessmentType assessmentType,
            @Param("fromDate") LocalDate fromDate,
            @Param("toDate") LocalDate toDate,
            @Param("includeArchived") boolean includeArchived,
            Pageable pageable);

    Optional<Assessment> findByIdAndResponsibleSpecialistId(UUID id, UUID responsibleSpecialistId);

    @Lock(LockModeType.OPTIMISTIC_FORCE_INCREMENT)
    @Query("select assessment from Assessment assessment where assessment.id = :id "
            + "and assessment.responsibleSpecialistId = :specialistId")
    Optional<Assessment> findForUpdateByIdAndResponsibleSpecialistId(
            @Param("id") UUID id, @Param("specialistId") UUID specialistId);
}
