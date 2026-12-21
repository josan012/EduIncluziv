package md.eduincluziv.user.repository;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import md.eduincluziv.user.entity.UserAccount;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import md.eduincluziv.user.api.AccountStatus;
import md.eduincluziv.user.api.Role;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;

public interface UserAccountRepository extends JpaRepository<UserAccount, UUID> {

    Optional<UserAccount> findByEmail(String normalizedEmail);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select user from UserAccount user where user.email = :email")
    Optional<UserAccount> findForUpdateByEmail(@Param("email") String normalizedEmail);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select user from UserAccount user where user.id = :userId")
    Optional<UserAccount> findForUpdateById(@Param("userId") UUID userId);

    boolean existsByEmail(String normalizedEmail);

    long countByRoleAndStatus(Role role, AccountStatus status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select user from UserAccount user where user.role = :role and user.status = :status order by user.id")
    List<UserAccount> findForRoleStatusUpdate(@Param("role") Role role, @Param("status") AccountStatus status);

    Page<UserAccount> findByEmailContainingIgnoreCaseOrDisplayNameContainingIgnoreCase(
            String email, String displayName, Pageable pageable);

    @Query("select user.id as id, user.displayName as displayName from UserAccount user where user.id in :userIds")
    List<UserDisplayNameProjection> findDisplayNamesByIdIn(@Param("userIds") Set<UUID> userIds);

    @Query(value = "select count(*) as \"registeredAccounts\", "
            + "count(*) filter (where account_status = 'SUSPENDED') as \"suspendedAccounts\", "
            + "count(*) filter (where account_status = 'ACTIVE' and role_code = 'NO_ROLE') as \"awaitingRoleAssignment\", "
            + "count(*) filter (where role_code = 'ADMIN') as \"administrators\", "
            + "count(*) filter (where role_code = 'PSYCHOLOGIST') as \"psychologists\", "
            + "count(*) filter (where role_code = 'PSYCHOPEDAGOGUE') as \"psychopedagogues\", "
            + "count(*) filter (where role_code = 'SUPPORT_TEACHER') as \"supportTeachers\", "
            + "count(*) filter (where role_code = 'NO_ROLE') as \"usersWithoutRole\" "
            + "from user_accounts", nativeQuery = true)
    AdminDashboardCountsProjection findDashboardCounts();

    interface UserDisplayNameProjection {
        UUID getId();

        String getDisplayName();
    }
}
