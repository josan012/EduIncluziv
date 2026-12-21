package md.eduincluziv.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Map;
import md.eduincluziv.common.security.SessionSummary;
import org.junit.jupiter.api.Test;
import org.springframework.session.FindByIndexNameSessionRepository;
import org.springframework.session.MapSession;
import org.springframework.session.Session;

class SessionRevocationServiceTest {

    @Test
    void listsOwnedSessionsUsingOpaqueReferencesAndRevokesOnlyTheSelectedSession() {
        @SuppressWarnings("unchecked")
        FindByIndexNameSessionRepository<Session> sessions = mock(FindByIndexNameSessionRepository.class);
        MapSession current = new MapSession("raw-current-session-id");
        MapSession other = new MapSession("raw-other-session-id");
        Map<String, Session> owned = Map.of(current.getId(), current, other.getId(), other);
        when(sessions.findByPrincipalName("user@example.org")).thenReturn(owned);
        SessionRevocationService service = new SessionRevocationService(sessions);

        var listing = service.list("user@example.org", current.getId());
        SessionSummary selected = listing.stream().filter(summary -> !summary.current()).findFirst().orElseThrow();

        assertThat(listing).hasSize(2);
        assertThat(listing).anySatisfy(summary -> {
            if (summary.current()) assertThat(summary.sessionReference()).isNotEqualTo(current.getId());
        });
        assertThat(selected.sessionReference()).isNotEqualTo(other.getId());
        assertThat(service.revoke("user@example.org", selected.sessionReference(), current.getId())).isFalse();
        verify(sessions).deleteById(other.getId());
    }

    @Test
    void revokesAllAndAllOtherSessionsThroughTheRepositoryPort() {
        @SuppressWarnings("unchecked")
        FindByIndexNameSessionRepository<Session> sessions = mock(FindByIndexNameSessionRepository.class);
        MapSession current = new MapSession("current-id");
        MapSession other = new MapSession("other-id");
        when(sessions.findByPrincipalName("user@example.org"))
                .thenReturn(Map.of(current.getId(), current, other.getId(), other));
        SessionRevocationService service = new SessionRevocationService(sessions);

        service.revokeOthers("user@example.org", current.getId());
        service.revokeAll("user@example.org");

        verify(sessions, org.mockito.Mockito.times(2)).deleteById(other.getId());
        verify(sessions).deleteById(current.getId());
    }
}
