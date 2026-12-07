package md.eduincluziv.audit.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import md.eduincluziv.audit.entity.AuditEvent;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Testcontainers(disabledWithoutDocker = true)
class AuditEventRepositoryIntegrationTest {
    @Container
    private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17-alpine");

    @DynamicPropertySource
    static void configureDatabase(DynamicPropertyRegistry properties) {
        properties.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        properties.add("spring.datasource.username", POSTGRES::getUsername);
        properties.add("spring.datasource.password", POSTGRES::getPassword);
        properties.add("spring.flyway.enabled", () -> true);
        properties.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
    }

    @Autowired private AuditEventRepository events;

    @Test
    void optionalFiltersCanAllBeOmittedOnPostgres() {
        events.saveAndFlush(new AuditEvent(null, "DASHBOARD_READ", "DASHBOARD", null,
                "SUCCEEDED", Instant.parse("2026-12-03T10:00:00Z")));

        var result = events.findFiltered(null, null, null, null, null,
                PageRequest.of(0, 10, Sort.by(Sort.Direction.DESC, "occurredAt")));

        assertThat(result.getContent()).hasSize(1);
        assertThat(result.getContent().getFirst().getOutcome()).isEqualTo("SUCCEEDED");
    }
}
