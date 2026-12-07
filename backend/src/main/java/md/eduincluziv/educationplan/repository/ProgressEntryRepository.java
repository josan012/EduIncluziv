package md.eduincluziv.educationplan.repository;

import java.util.UUID;
import md.eduincluziv.educationplan.entity.ProgressEntry;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProgressEntryRepository extends JpaRepository<ProgressEntry, UUID> {
    Page<ProgressEntry> findAllByEducationPlanIdAndObjectiveId(UUID educationPlanId,
                                                                UUID objectiveId,
                                                                Pageable pageable);
}
