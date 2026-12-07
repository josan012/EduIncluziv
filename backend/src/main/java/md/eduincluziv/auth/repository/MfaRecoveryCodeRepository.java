package md.eduincluziv.auth.repository;

import java.util.List;
import java.util.UUID;
import jakarta.persistence.LockModeType;
import md.eduincluziv.auth.entity.MfaRecoveryCode;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

public interface MfaRecoveryCodeRepository extends JpaRepository<MfaRecoveryCode, UUID> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    List<MfaRecoveryCode> findAllByUserIdAndUsedAtIsNull(UUID userId);
    void deleteAllByUserId(UUID userId);
}

