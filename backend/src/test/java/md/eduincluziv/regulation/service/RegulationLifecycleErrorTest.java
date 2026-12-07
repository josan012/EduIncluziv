package md.eduincluziv.regulation.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import md.eduincluziv.audit.service.AuditService;
import md.eduincluziv.common.exception.ApiException;
import md.eduincluziv.document.infrastructure.DocumentStorage;
import md.eduincluziv.regulation.domain.RegulationCategory;
import md.eduincluziv.regulation.entity.Regulation;
import md.eduincluziv.regulation.dto.RegulationMetadataRequest;
import md.eduincluziv.regulation.repository.RegulationRepository;
import md.eduincluziv.security.AuthenticatedUser;
import md.eduincluziv.user.domain.Role;
import md.eduincluziv.user.service.UserAccessService;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class RegulationLifecycleErrorTest {

    @Test
    void updatingArchivedRegulationReturnsConflict() {
        RegulationRepository regulations = mock(RegulationRepository.class);
        UserAccessService access = mock(UserAccessService.class);
        AuditService audit = mock(AuditService.class);
        UUID actorId = UUID.randomUUID();
        UUID regulationId = UUID.randomUUID();
        AuthenticatedUser actor = new AuthenticatedUser(actorId, "admin@example.org", "Admin", "", Role.ADMIN);
        Regulation regulation = regulation(regulationId);
        regulation.archive(Instant.now());
        when(access.requireActiveRole(actorId, Set.of(Role.ADMIN))).thenReturn(Role.ADMIN);
        when(regulations.findById(regulationId)).thenReturn(Optional.of(regulation));
        RegulationService service = new RegulationService(regulations, access, mock(DocumentStorage.class),
                Clock.systemUTC(), audit);
        RegulationMetadataRequest request = new RegulationMetadataRequest("Title", "Description",
                RegulationCategory.REGULATION, null, null, Set.of());

        assertThatThrownBy(() -> service.update(actor, regulationId, request))
                .isInstanceOf(ApiException.class)
                .extracting(error -> ((ApiException) error).getStatus())
                .isEqualTo(HttpStatus.CONFLICT);

        verifyNoInteractions(audit);
    }

    @Test
    void repeatedArchiveReturnsConflict() {
        RegulationRepository regulations = mock(RegulationRepository.class);
        UserAccessService access = mock(UserAccessService.class);
        AuditService audit = mock(AuditService.class);
        UUID actorId = UUID.randomUUID();
        UUID regulationId = UUID.randomUUID();
        AuthenticatedUser actor = new AuthenticatedUser(actorId, "admin@example.org", "Admin", "", Role.ADMIN);
        Regulation regulation = regulation(regulationId);
        regulation.archive(Instant.now());
        when(access.requireActiveRole(actorId, Set.of(Role.ADMIN))).thenReturn(Role.ADMIN);
        when(regulations.findById(regulationId)).thenReturn(Optional.of(regulation));
        RegulationService service = new RegulationService(regulations, access, mock(DocumentStorage.class),
                Clock.systemUTC(), audit);

        assertThatThrownBy(() -> service.archive(actor, regulationId))
                .isInstanceOf(ApiException.class)
                .satisfies(error -> assertThat(((ApiException) error).getStatus()).isEqualTo(HttpStatus.CONFLICT));

        verifyNoInteractions(audit);
    }

    private Regulation regulation(UUID id) {
        return new Regulation("Title", "Description", RegulationCategory.REGULATION, UUID.randomUUID().toString(),
                "policy.pdf", "application/pdf", 100, "a".repeat(64), null, null, id, Set.of(), Instant.now());
    }
}
