package md.eduincluziv.auth.repository;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import jakarta.persistence.LockModeType;
import md.eduincluziv.auth.domain.AuthTokenPurpose;
import md.eduincluziv.auth.entity.AuthActionToken;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AuthActionTokenRepository extends JpaRepository<AuthActionToken, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from AuthActionToken t join fetch t.user where t.tokenHash = :hash " +
            "and t.purpose = :purpose and t.consumedAt is null and t.expiresAt > :now")
    Optional<AuthActionToken> findUsable(
            @Param("hash") String hash,
            @Param("purpose") AuthTokenPurpose purpose,
            @Param("now") Instant now);

    @Modifying
    @Query("delete from AuthActionToken t where t.user.id = :userId and t.purpose = :purpose and t.consumedAt is null")
    void deleteUnconsumed(@Param("userId") UUID userId, @Param("purpose") AuthTokenPurpose purpose);
}
