package md.eduincluziv.educationplan.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.time.LocalDate;
import jakarta.persistence.LockModeType;
import md.eduincluziv.educationplan.entity.ObjectiveRecord;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ObjectiveRepository extends JpaRepository<ObjectiveRecord, UUID> {
    List<ObjectiveRecord> findTop501ByEducationPlanIdOrderByDisplayOrderAscIdAsc(UUID educationPlanId);

    Optional<ObjectiveRecord> findByIdAndEducationPlanId(UUID id, UUID educationPlanId);

    @Lock(LockModeType.OPTIMISTIC_FORCE_INCREMENT)
    @Query("select objective from ObjectiveRecord objective where objective.id = :id and objective.educationPlanId = :planId")
    Optional<ObjectiveRecord> findForUpdate(@Param("id") UUID id, @Param("planId") UUID planId);

    long countByEducationPlanId(UUID educationPlanId);

    @Query("""
            select case when count(objective) > 0 then true else false end
            from ObjectiveRecord objective
            where objective.educationPlanId = :planId
              and objective.dueDate is not null
              and (objective.dueDate < :startDate or objective.dueDate > :endDate)
            """)
    boolean existsDueDateOutsidePlan(@Param("planId") UUID planId,
                                     @Param("startDate") LocalDate startDate,
                                     @Param("endDate") LocalDate endDate);
}
