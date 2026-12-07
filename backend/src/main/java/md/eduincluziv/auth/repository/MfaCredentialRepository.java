package md.eduincluziv.auth.repository;

import java.util.Optional;
import java.util.UUID;
import jakarta.persistence.LockModeType;
import md.eduincluziv.auth.entity.MfaCredential;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

public interface MfaCredentialRepository extends JpaRepository<MfaCredential, UUID> {
    Optional<MfaCredential> findByUserId(UUID userId);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<MfaCredential> findForUpdateByUserId(UUID userId);
    void deleteByUserId(UUID userId);
}
