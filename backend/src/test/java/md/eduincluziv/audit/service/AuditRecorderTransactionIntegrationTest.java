package md.eduincluziv.audit.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import md.eduincluziv.audit.entity.AuditEvent;
import md.eduincluziv.audit.repository.AuditEventRepository;
import md.eduincluziv.common.audit.AuditRecorder;
import md.eduincluziv.user.api.UserDirectoryQuery;
import md.eduincluziv.user.entity.UserAccount;
import md.eduincluziv.user.repository.UserAccountRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK)
@ActiveProfiles("test")
@Testcontainers
class AuditRecorderTransactionIntegrationTest {

    @Container
    private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17-alpine");

    @Autowired
    private AuditRecorder recorder;

    @Autowired
    private AuditEventRepository events;

    @Autowired
    private UserAccountRepository users;

    @Autowired
    private UserDirectoryQuery directory;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @DynamicPropertySource
    static void configureIsolatedDatabase(DynamicPropertyRegistry registry) {
        registry.add("DATABASE_URL", POSTGRES::getJdbcUrl);
        registry.add("DATABASE_USERNAME", POSTGRES::getUsername);
        registry.add("DATABASE_PASSWORD", POSTGRES::getPassword);
        registry.add("INITIAL_ADMIN_EMAIL", () -> "");
        registry.add("INITIAL_ADMIN_PASSWORD", () -> "");
        registry.add("DOCUMENT_STORAGE_PATH", () -> "target/test-private-documents");
    }

    @Test
    void normalAuditRecordPersistsAttributionAndResourceValues() {
        UUID actorId = saveAdministrator("Normal Audit Actor").getId();
        UUID resourceId = UUID.randomUUID();

        recorder.record(actorId, "E1_NORMAL_SUCCESS", "E1_TEST", resourceId, "SUCCEEDED");

        AuditEvent record = singleRecord("E1_NORMAL_SUCCESS");
        assertThat(record.getActorUserId()).isEqualTo(actorId);
        assertThat(record.getResourceType()).isEqualTo("E1_TEST");
        assertThat(record.getResourceId()).isEqualTo(resourceId.toString());
        assertThat(record.getOutcome()).isEqualTo("SUCCEEDED");
    }

    @Test
    void normalAuditRecordJoinsAndRollsBackWithTheCallerTransaction() {
        assertThatThrownBy(() -> transaction().executeWithoutResult(status -> {
            recorder.record(null, "E1_NORMAL_ROLLBACK", "E1_TEST", UUID.randomUUID(), "SUCCEEDED");
            assertThat(records("E1_NORMAL_ROLLBACK")).hasSize(1);
            throw new RollbackOperation();
        })).isInstanceOf(RollbackOperation.class);

        assertThat(records("E1_NORMAL_ROLLBACK")).isEmpty();
    }

    @Test
    void sensitiveAccessRecordCommitsInItsOwnTransactionWhenTheCallerRollsBack() {
        UUID actorId = saveAdministrator("Sensitive Audit Actor").getId();
        UUID resourceId = UUID.randomUUID();

        assertThatThrownBy(() -> transaction().executeWithoutResult(status -> {
            recorder.recordSensitiveAccess(actorId, "E1_SENSITIVE_ROLLBACK", "E1_TEST", resourceId,
                    "SUCCEEDED");
            throw new RollbackOperation();
        })).isInstanceOf(RollbackOperation.class);

        AuditEvent record = singleRecord("E1_SENSITIVE_ROLLBACK");
        assertThat(record.getActorUserId()).isEqualTo(actorId);
        assertThat(record.getResourceId()).isEqualTo(resourceId.toString());
    }

    @Test
    void persistenceFailuresPropagateForBothAuditOperations() {
        String invalidAction = "X".repeat(81);

        assertThatThrownBy(() -> recorder.record(null, invalidAction, "E1_TEST", null, "SUCCEEDED"))
                .isInstanceOf(RuntimeException.class);
        assertThatThrownBy(() -> recorder.recordSensitiveAccess(null, invalidAction, "E1_TEST", null,
                "SUCCEEDED")).isInstanceOf(RuntimeException.class);
    }

    @Test
    void directoryLookupPreservesSuspendedActorAttributionAndOmitsMissingUsers() {
        Instant now = Instant.parse("2026-12-20T12:00:00Z");
        String suffix = UUID.randomUUID().toString();
        UserAccount administrator = UserAccount.initialAdministrator(
                "e1-admin-" + suffix + "@example.invalid", "fictional-test-hash", "Audit Administrator", now);
        UserAccount suspended = UserAccount.initialAdministrator(
                "e1-suspended-" + suffix + "@example.invalid", "fictional-test-hash", "Former Specialist", now);
        suspended.suspend(now);
        users.saveAllAndFlush(Set.of(administrator, suspended));
        UUID missingId = UUID.randomUUID();

        var result = directory.displayNamesByIds(administrator.getId(), Set.of(suspended.getId(), missingId));

        assertThat(result).containsExactly(java.util.Map.entry(suspended.getId(), "Former Specialist"));
    }

    private TransactionTemplate transaction() {
        return new TransactionTemplate(transactionManager);
    }

    private AuditEvent singleRecord(String action) {
        java.util.List<AuditEvent> matches = records(action);
        assertThat(matches).hasSize(1);
        return matches.getFirst();
    }

    private java.util.List<AuditEvent> records(String action) {
        return events.findFiltered(null, action, "E1_TEST", null, null,
                org.springframework.data.domain.PageRequest.of(0, 20)).getContent();
    }

    private UserAccount saveAdministrator(String displayName) {
        Instant now = Instant.parse("2026-12-20T12:00:00Z");
        String suffix = UUID.randomUUID().toString();
        return users.saveAndFlush(UserAccount.initialAdministrator(
                "e1-audit-" + suffix + "@example.invalid", "fictional-test-hash", displayName, now));
    }

    private static final class RollbackOperation extends RuntimeException {
        private static final long serialVersionUID = 1L;
    }
}
