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
            + "participant.professionalSession.id, participant.studentId) "
            + "from SessionParticipant participant where participant.professionalSession.id in :sessionIds")
    List<SessionParticipantReference> findReferencesBySessionIds(@Param("sessionIds") Collection<UUID> sessionIds);

    @Query("select new md.eduincluziv.session.repository.SessionParticipantReference("
            + "participant.professionalSession.id, participant.studentId) "
            + "from SessionParticipant participant where participant.professionalSession.id = :sessionId")
    List<SessionParticipantReference> findReferencesBySessionId(@Param("sessionId") UUID sessionId);

    @Query("select participant.studentId from SessionParticipant participant "
            + "where participant.professionalSession.id = :sessionId")
    List<UUID> findStudentIdsBySessionId(@Param("sessionId") UUID sessionId);

    @Query("select participant.studentId from SessionParticipant participant "
            + "where participant.professionalSession.id in :sessionIds")
    List<UUID> findStudentIdsBySessionIds(@Param("sessionIds") Collection<UUID> sessionIds);

    @Query(value = "select distinct participant.studentId from SessionParticipant participant "
            + "join participant.professionalSession session "
            + "where session.responsibleSpecialistId = :specialistId and session.archivedAt is null "
            + "and session.sessionDate >= coalesce(:fromDate, session.sessionDate) "
            + "and session.sessionDate <= coalesce(:toDate, session.sessionDate) "
            + "and session.activityType = coalesce(:activityType, session.activityType)",
            countQuery = "select count(distinct participant.studentId) from SessionParticipant participant "
                    + "join participant.professionalSession session "
                    + "where session.responsibleSpecialistId = :specialistId and session.archivedAt is null "
                    + "and session.sessionDate >= coalesce(:fromDate, session.sessionDate) "
                    + "and session.sessionDate <= coalesce(:toDate, session.sessionDate) "
                    + "and session.activityType = coalesce(:activityType, session.activityType)")
    org.springframework.data.domain.Page<UUID> findDistinctOwnedParticipantIds(
            @Param("specialistId") UUID specialistId,
            @Param("fromDate") java.time.LocalDate fromDate,
            @Param("toDate") java.time.LocalDate toDate,
            @Param("activityType") md.eduincluziv.session.domain.ActivityType activityType,
            org.springframework.data.domain.Pageable pageable);

    @Modifying
    @Query("delete from SessionParticipant participant where participant.professionalSession.id = :sessionId")
    void deleteAllBySessionId(@Param("sessionId") UUID sessionId);

    long countByProfessionalSessionId(UUID sessionId);
}
