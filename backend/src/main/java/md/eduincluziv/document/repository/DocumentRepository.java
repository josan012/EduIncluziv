package md.eduincluziv.document.repository;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.Collection;
import java.util.UUID;
import md.eduincluziv.document.domain.DocumentStatus;
import md.eduincluziv.document.entity.DocumentRecord;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface DocumentRepository extends JpaRepository<DocumentRecord, UUID> {
    Optional<DocumentRecord> findByIdAndStudentId(UUID id, UUID studentId);
    Page<DocumentRecord> findAllByStudentIdAndStatus(UUID studentId, DocumentStatus status, Pageable pageable);
    Page<DocumentRecord> findAllByStudentIdAndStatusIn(UUID studentId, Collection<DocumentStatus> statuses,
                                                        Pageable pageable);
    @Query("select document.storageKey from DocumentRecord document")
    Set<String> findAllStorageKeyBy();
    List<DocumentRecord> findAllByStatusIn(Collection<DocumentStatus> statuses);
}
