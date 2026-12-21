package md.eduincluziv.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import javax.sql.DataSource;
import md.eduincluziv.auth.domain.AuthTokenPurpose;
import md.eduincluziv.auth.entity.AuthActionToken;
import md.eduincluziv.auth.entity.MfaCredential;
import md.eduincluziv.auth.entity.MfaRecoveryCode;
import md.eduincluziv.auth.repository.AuthActionTokenRepository;
import md.eduincluziv.auth.repository.MfaCredentialRepository;
import md.eduincluziv.auth.repository.MfaRecoveryCodeRepository;
import md.eduincluziv.user.api.AccountAuthenticationOperations;
import md.eduincluziv.user.entity.UserAccount;
import md.eduincluziv.user.repository.UserAccountRepository;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationInfo;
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
class PostgresFlywayIntegrationTest {

    private static final List<String> EXPECTED_MIGRATION_VERSIONS = List.of(
            "1", "2", "3", "4", "5", "6", "7", "8", "9", "10", "11", "12");

    @Container
    private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17-alpine");

    @Autowired
    private Flyway flyway;

    @Autowired
    private DataSource dataSource;

    @Autowired
    private UserAccountRepository users;

    @Autowired
    private AuthActionTokenRepository actionTokens;

    @Autowired
    private MfaCredentialRepository mfaCredentials;

    @Autowired
    private MfaRecoveryCodeRepository recoveryCodes;

    @Autowired
    private AccountAuthenticationOperations accountAuthentication;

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
    void applicationStartsAndFlywayValidatesEveryExpectedMigration() {
        flyway.validate();

        List<String> appliedVersions = Arrays.stream(flyway.info().applied())
                .map(MigrationInfo::getVersion)
                .map(version -> version.getVersion())
                .toList();

        assertThat(appliedVersions).containsExactlyElementsOf(EXPECTED_MIGRATION_VERSIONS);
        assertThat(flyway.info().pending()).isEmpty();
        assertThat(dataSource).isNotNull();
    }

    @Test
    void freshSchemaContainsRequiredTablesColumnsAndConstraints() throws Exception {
        try (Connection connection = dataSource.getConnection()) {
            assertThat(tableExists(connection, "students")).isTrue();
            assertThat(tableExists(connection, "student_specialist_assignments")).isTrue();
            assertThat(tableExists(connection, "professional_sessions")).isTrue();
            assertThat(tableExists(connection, "appointments")).isTrue();
            assertThat(tableExists(connection, "education_plans")).isTrue();
            assertThat(tableExists(connection, "documents")).isTrue();
            assertThat(tableExists(connection, "reports")).isTrue();
            assertThat(tableExists(connection, "blog_attachments")).isTrue();
            assertThat(tableExists(connection, "notifications")).isTrue();
            assertThat(tableExists(connection, "audit_events")).isTrue();
            assertThat(tableExists(connection, "spring_session")).isTrue();

            assertThat(columnExists(connection, "mfa_credentials", "last_used_totp_step")).isTrue();
            assertAuthUserReference(connection, "auth_action_tokens", "auth_action_tokens_user_id_fkey");
            assertAuthUserReference(connection, "mfa_credentials", "mfa_credentials_user_id_fkey");
            assertAuthUserReference(connection, "mfa_recovery_codes", "mfa_recovery_codes_user_id_fkey");
            assertThat(constraintDefinition(connection, "mfa_credentials", "mfa_credentials_user_id_key"))
                    .contains("UNIQUE (user_id)");
            assertThat(columnExists(connection, "documents", "scan_status")).isTrue();
            assertThat(columnExists(connection, "blog_attachments", "media_type")).isTrue();
            assertThat(columnExists(connection, "reports", "academic_year")).isTrue();

            assertThat(indexDefinition(connection, "students", "students_registration_code_uq"))
                    .contains("UNIQUE", "upper(", "registration_code");
            assertThat(constraintDefinition(connection, "documents", "documents_student_id_fkey"))
                    .contains("FOREIGN KEY", "REFERENCES students");
            assertThat(constraintDefinition(connection, "documents", "documents_release_scan_check"))
                    .contains("scan_status");
            assertThat(constraintDefinition(connection, "appointments", "appointments_no_specialist_overlap"))
                    .contains("EXCLUDE");
            assertThat(constraintDefinition(connection, "notifications", "notifications_source_event_key_key"))
                    .contains("UNIQUE (source_event_key)");
            assertThat(constraintDefinition(connection, "blog_attachments", "blog_attachments_media_check"))
                    .contains("application/pdf");
            assertThat(triggerExists(connection, "audit_events", "audit_events_append_only")).isTrue();

            verifyAuditOutcomeConstraint(connection);
        }
    }

    @Test
    void authOwnedEntitiesPersistAndQueryStableUserIdentifiersThroughPostgres() {
        Instant now = Instant.parse("2026-12-01T12:00:00Z");
        UserAccount user = users.saveAndFlush(UserAccount.initialAdministrator(
                "e2-" + UUID.randomUUID() + "@example.org", "fictional-password-hash", "Test Administrator", now));
        UUID userId = user.getId();
        AuthActionToken token = actionTokens.saveAndFlush(new AuthActionToken(userId, "e".repeat(64),
                AuthTokenPurpose.EMAIL_VERIFICATION, now.plusSeconds(600), now));
        MfaCredential credential = mfaCredentials.saveAndFlush(new MfaCredential(userId, "test-ciphertext", now));
        MfaRecoveryCode recoveryCode = recoveryCodes.saveAndFlush(new MfaRecoveryCode(userId, "f".repeat(64), now));

        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            assertThat(actionTokens.findUsable("e".repeat(64), AuthTokenPurpose.EMAIL_VERIFICATION, now)
                    .orElseThrow().getUserId()).isEqualTo(userId);
            assertThat(mfaCredentials.findForUpdateByUserId(userId).orElseThrow().getUserId())
                    .isEqualTo(userId);
            assertThat(recoveryCodes.findAllByUserIdAndUsedAtIsNull(userId))
                    .extracting(MfaRecoveryCode::getId).containsExactly(recoveryCode.getId());
        });
        assertThat(token.getUserId()).isEqualTo(userId);
    }

    @Test
    void authForeignKeysRejectUnknownUserIdentifiers() {
        Instant now = Instant.parse("2026-12-01T12:00:00Z");

        assertThatThrownBy(() -> actionTokens.saveAndFlush(new AuthActionToken(UUID.randomUUID(), "d".repeat(64),
                AuthTokenPurpose.EMAIL_VERIFICATION, now.plusSeconds(600), now)))
                .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
    }

    @Test
    void authAndUserCredentialChangesRollBackTogether() {
        Instant now = Instant.parse("2026-12-01T12:00:00Z");
        UserAccount user = users.saveAndFlush(UserAccount.initialAdministrator(
                "rollback-" + UUID.randomUUID() + "@example.org", "original-test-hash", "Rollback Test", now));
        String tokenHash = "c".repeat(64);
        AuthActionToken token = actionTokens.saveAndFlush(new AuthActionToken(user.getId(), tokenHash,
                AuthTokenPurpose.PASSWORD_RESET, now.plusSeconds(600), now));
        TransactionTemplate transaction = new TransactionTemplate(transactionManager);

        assertThatThrownBy(() -> transaction.executeWithoutResult(status -> {
            accountAuthentication.completePasswordRecovery(user.getId(), "new-fictional-password");
            actionTokens.findUsable(tokenHash, AuthTokenPurpose.PASSWORD_RESET, now).orElseThrow()
                    .consume(now);
            throw new IllegalStateException("force rollback after both owner writes");
        })).isInstanceOf(IllegalStateException.class)
                .hasMessage("force rollback after both owner writes");

        assertThat(users.findById(user.getId()).orElseThrow().getPasswordHash()).isEqualTo("original-test-hash");
        assertThat(actionTokens.findById(token.getId()).orElseThrow().getConsumedAt()).isNull();
    }

    private static boolean tableExists(Connection connection, String tableName) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT to_regclass(?) IS NOT NULL")) {
            statement.setString(1, "public." + tableName);
            try (ResultSet resultSet = statement.executeQuery()) {
                return resultSet.next() && resultSet.getBoolean(1);
            }
        }
    }

    private static boolean columnExists(Connection connection, String tableName, String columnName)
            throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
                SELECT EXISTS (
                    SELECT 1 FROM information_schema.columns
                    WHERE table_schema = 'public' AND table_name = ? AND column_name = ?
                )
                """)) {
            statement.setString(1, tableName);
            statement.setString(2, columnName);
            try (ResultSet resultSet = statement.executeQuery()) {
                return resultSet.next() && resultSet.getBoolean(1);
            }
        }
    }

    private static void assertAuthUserReference(Connection connection, String tableName, String constraintName)
            throws SQLException {
        assertThat(columnType(connection, tableName, "user_id")).isEqualTo("uuid");
        assertThat(columnNullable(connection, tableName, "user_id")).isFalse();
        assertThat(constraintDefinition(connection, tableName, constraintName))
                .contains("FOREIGN KEY (user_id)", "REFERENCES user_accounts(id)");
    }

    private static String columnType(Connection connection, String tableName, String columnName)
            throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
                SELECT data_type FROM information_schema.columns
                WHERE table_schema = 'public' AND table_name = ? AND column_name = ?
                """)) {
            statement.setString(1, tableName);
            statement.setString(2, columnName);
            try (ResultSet resultSet = statement.executeQuery()) {
                assertThat(resultSet.next()).isTrue();
                return resultSet.getString(1);
            }
        }
    }

    private static boolean columnNullable(Connection connection, String tableName, String columnName)
            throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
                SELECT is_nullable = 'YES' FROM information_schema.columns
                WHERE table_schema = 'public' AND table_name = ? AND column_name = ?
                """)) {
            statement.setString(1, tableName);
            statement.setString(2, columnName);
            try (ResultSet resultSet = statement.executeQuery()) {
                assertThat(resultSet.next()).isTrue();
                return resultSet.getBoolean(1);
            }
        }
    }

    private static String constraintDefinition(Connection connection, String tableName, String constraintName)
            throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
                SELECT pg_get_constraintdef(oid)
                FROM pg_constraint
                WHERE conrelid = to_regclass(?) AND conname = ?
                """)) {
            statement.setString(1, "public." + tableName);
            statement.setString(2, constraintName);
            try (ResultSet resultSet = statement.executeQuery()) {
                assertThat(resultSet.next()).as("constraint %s on %s exists", constraintName, tableName).isTrue();
                return resultSet.getString(1);
            }
        }
    }

    private static String indexDefinition(Connection connection, String tableName, String indexName)
            throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
                SELECT indexdef
                FROM pg_indexes
                WHERE schemaname = 'public' AND tablename = ? AND indexname = ?
                """)) {
            statement.setString(1, tableName);
            statement.setString(2, indexName);
            try (ResultSet resultSet = statement.executeQuery()) {
                assertThat(resultSet.next()).as("index %s on %s exists", indexName, tableName).isTrue();
                return resultSet.getString(1);
            }
        }
    }

    private static boolean triggerExists(Connection connection, String tableName, String triggerName)
            throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
                SELECT EXISTS (
                    SELECT 1
                    FROM pg_trigger trigger
                    JOIN pg_class table_ref ON table_ref.oid = trigger.tgrelid
                    JOIN pg_namespace schema_ref ON schema_ref.oid = table_ref.relnamespace
                    WHERE schema_ref.nspname = 'public'
                      AND table_ref.relname = ?
                      AND trigger.tgname = ?
                      AND NOT trigger.tgisinternal
                )
                """)) {
            statement.setString(1, tableName);
            statement.setString(2, triggerName);
            try (ResultSet resultSet = statement.executeQuery()) {
                return resultSet.next() && resultSet.getBoolean(1);
            }
        }
    }

    private static void verifyAuditOutcomeConstraint(Connection connection) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.executeUpdate("""
                    INSERT INTO audit_events (id, action, resource_type, outcome, occurred_at)
                    VALUES ('7c990d1a-e07c-43bd-a983-6d0f03f6a185', 'DASHBOARD_READ', 'DASHBOARD', 'SUCCEEDED', now())
                    """);

            assertThatThrownBy(() -> statement.executeUpdate("""
                    INSERT INTO audit_events (id, action, resource_type, outcome, occurred_at)
                    VALUES ('4d67947a-0268-4ec3-a107-11feb0eb0f0f', 'DASHBOARD_READ', 'DASHBOARD', 'AUTHORIZED', now())
                    """))
                    .isInstanceOf(SQLException.class)
                    .hasMessageContaining("audit_events_outcome_check");
        }
    }
}
