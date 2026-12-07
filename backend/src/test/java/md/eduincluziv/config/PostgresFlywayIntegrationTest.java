package md.eduincluziv.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers(disabledWithoutDocker = true)
class PostgresFlywayIntegrationTest {

    @Container
    private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17-alpine");

    @Test
    void flywayAppliesVersionedMigrationToFreshPostgresDatabase() throws Exception {
        Flyway flyway = Flyway.configure()
                .dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
                .locations("classpath:db/migration")
                .load();

        assertThat(flyway.migrate().migrationsExecuted).isEqualTo(10);

        try (Connection connection = DriverManager.getConnection(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
             Statement statement = connection.createStatement();
             ResultSet resultSet = statement.executeQuery("""
                     SELECT to_regclass('public.user_accounts') IS NOT NULL
                        AND to_regclass('public.auth_action_tokens') IS NOT NULL
                        AND to_regclass('public.audit_events') IS NOT NULL
                        AND to_regclass('public.spring_session') IS NOT NULL
                        AND to_regclass('public.school_classes') IS NOT NULL
                        AND to_regclass('public.students') IS NOT NULL
                        AND to_regclass('public.student_specialist_assignments') IS NOT NULL
                        AND to_regclass('public.assessments') IS NOT NULL
                        AND to_regclass('public.professional_sessions') IS NOT NULL
                        AND to_regclass('public.session_participants') IS NOT NULL
                        AND to_regclass('public.education_plans') IS NOT NULL
                        AND to_regclass('public.objectives') IS NOT NULL
                        AND to_regclass('public.progress_entries') IS NOT NULL
                        AND to_regclass('public.documents') IS NOT NULL
                        AND to_regclass('public.reports') IS NOT NULL
                        AND to_regclass('public.blog_posts') IS NOT NULL
                        AND to_regclass('public.blog_attachments') IS NOT NULL
                        AND to_regclass('public.regulations') IS NOT NULL
                        AND to_regclass('public.notifications') IS NOT NULL
                        AND EXISTS (SELECT 1 FROM pg_trigger WHERE tgname = 'audit_events_append_only')
                        AND EXISTS (
                            SELECT 1 FROM information_schema.columns
                            WHERE table_schema = 'public' AND table_name = 'mfa_credentials'
                              AND column_name = 'last_used_totp_step'
                        )
                        AND EXISTS (
                            SELECT 1 FROM information_schema.columns
                            WHERE table_schema = 'public' AND table_name = 'documents'
                              AND column_name = 'scan_status'
                        )
                     """)) {
            assertThat(resultSet.next()).isTrue();
            assertThat(resultSet.getBoolean(1)).isTrue();
            statement.executeUpdate("""
                    INSERT INTO audit_events (id, action, resource_type, outcome, occurred_at)
                    VALUES (gen_random_uuid(), 'DASHBOARD_READ', 'DASHBOARD', 'SUCCEEDED', now())
                    """);
            org.assertj.core.api.Assertions.assertThatThrownBy(() -> statement.executeUpdate("""
                    INSERT INTO audit_events (id, action, resource_type, outcome, occurred_at)
                    VALUES (gen_random_uuid(), 'DASHBOARD_READ', 'DASHBOARD', 'AUTHORIZED', now())
                    """))
                    .isInstanceOf(java.sql.SQLException.class)
                    .hasMessageContaining("audit_events_outcome_check");
        }
    }
}
