package md.eduincluziv.regulation.repository;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import md.eduincluziv.regulation.domain.RegulationStatus;
import md.eduincluziv.regulation.entity.Regulation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

public interface RegulationRepository extends JpaRepository<Regulation, UUID>, JpaSpecificationExecutor<Regulation> {
    Optional<Regulation> findByIdAndStatus(UUID id, RegulationStatus status);

    @Query("select regulation.storageKey from Regulation regulation")
    Set<String> findAllStorageKeys();
}
