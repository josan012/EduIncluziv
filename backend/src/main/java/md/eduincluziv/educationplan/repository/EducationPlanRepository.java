package md.eduincluziv.educationplan.repository;

import java.util.Optional;
import java.util.UUID;
import jakarta.persistence.LockModeType;
import md.eduincluziv.educationplan.domain.EducationPlanStatus;
import md.eduincluziv.educationplan.entity.EducationPlan;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface EducationPlanRepository extends JpaRepository<EducationPlan, UUID> {

    @Query("select plan.studentId from EducationPlan plan "
            + "where plan.id = :planId and plan.responsibleSpecialistId = :specialistId")
    Optional<UUID> findStudentIdByIdAndResponsibleSpecialistId(
            @Param("planId") UUID planId, @Param("specialistId") UUID specialistId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select plan from EducationPlan plan where plan.id = :planId "
            + "and plan.responsibleSpecialistId = :specialistId")
    Optional<EducationPlan> findForUpdateByIdAndResponsibleSpecialistId(@Param("planId") UUID planId,
                                                                       @Param("specialistId") UUID specialistId);

    @Query(value = """
            select plan from EducationPlan plan
            where (:studentId is null or plan.studentId = :studentId)
              and (:academicYear is null or plan.academicYear = :academicYear)
              and (:status is null or plan.status = :status)
            """,
            countQuery = """
            select count(plan) from EducationPlan plan
            where (:studentId is null or plan.studentId = :studentId)
              and (:academicYear is null or plan.academicYear = :academicYear)
              and (:status is null or plan.status = :status)
            """)
    Page<EducationPlan> findCandidates(@Param("studentId") UUID studentId,
                                       @Param("academicYear") String academicYear,
                                       @Param("status") EducationPlanStatus status,
                                       Pageable pageable);
}
