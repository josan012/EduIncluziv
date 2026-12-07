package md.eduincluziv.session.repository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import md.eduincluziv.session.entity.SessionParticipant;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SessionParticipantRepository extends JpaRepository<SessionParticipant, UUID> {

    @Query("select new md.eduincluziv.session.repository.SessionParticipantReference("
            + "participant.professionalSession.id, participant.student.id, participant.student.firstName, "
            + "participant.student.lastName, participant.student.registrationCode) "
            + "from SessionParticipant participant where participant.professionalSession.id in :sessionIds")
    List<SessionParticipantReference> findReferencesBySessionIds(@Param("sessionIds") Collection<UUID> sessionIds);

    @Query("select new md.eduincluziv.session.repository.SessionParticipantReference("
            + "participant.professionalSession.id, participant.student.id, participant.student.firstName, "
            + "participant.student.lastName, participant.student.registrationCode) "
            + "from SessionParticipant participant where participant.professionalSession.id = :sessionId")
    List<SessionParticipantReference> findReferencesBySessionId(@Param("sessionId") UUID sessionId);

    @Query("select participant.student.id from SessionParticipant participant "
            + "where participant.professionalSession.id = :sessionId")
    List<UUID> findStudentIdsBySessionId(@Param("sessionId") UUID sessionId);

    @Modifying
    @Query("delete from SessionParticipant participant where participant.professionalSession.id = :sessionId")
    void deleteAllBySessionId(@Param("sessionId") UUID sessionId);

    long countByProfessionalSessionId(UUID sessionId);
}
