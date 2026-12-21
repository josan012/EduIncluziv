package md.eduincluziv.session.repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import md.eduincluziv.session.domain.ActivityType;
import md.eduincluziv.session.entity.ProfessionalSession;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;

public interface ProfessionalSessionRepository extends JpaRepository<ProfessionalSession, UUID> {

    @Query("select new md.eduincluziv.session.repository.ReportSessionCount(participant.studentId, count(distinct session.id)) "
            + "from ProfessionalSession session join SessionParticipant participant "
            + "on participant.professionalSession = session where participant.studentId in :studentIds "
            + "and session.archivedAt is null and session.sessionDate between :fromDate and :toDate "
            + "and not exists (select otherParticipant.id from SessionParticipant otherParticipant "
            + "where otherParticipant.professionalSession = session and otherParticipant.studentId not in :studentIds) "
            + "group by participant.studentId")
    List<ReportSessionCount> countForStudentsAndPeriod(@Param("studentIds") List<UUID> studentIds,
                                                       @Param("fromDate") LocalDate fromDate,
                                                       @Param("toDate") LocalDate toDate);

    @Query(value = """
            select session from ProfessionalSession session
            where session.responsibleSpecialistId = :specialistId
              and session.archivedAt is null
              and session.sessionDate >= coalesce(:fromDate, session.sessionDate)
              and session.sessionDate <= coalesce(:toDate, session.sessionDate)
              and session.activityType = coalesce(:activityType, session.activityType)
            """,
            countQuery = """
            select count(session) from ProfessionalSession session
            where session.responsibleSpecialistId = :specialistId
              and session.archivedAt is null
              and session.sessionDate >= coalesce(:fromDate, session.sessionDate)
              and session.sessionDate <= coalesce(:toDate, session.sessionDate)
              and session.activityType = coalesce(:activityType, session.activityType)
            """)
    Page<ProfessionalSession> findOwnedCandidates(@Param("specialistId") UUID specialistId,
                                                  @Param("fromDate") LocalDate fromDate,
                                                  @Param("toDate") LocalDate toDate,
                                                  @Param("activityType") ActivityType activityType,
                                                  Pageable pageable);

    @Query(value = """
            select session from ProfessionalSession session
            where session.archivedAt is null
              and exists (select participant.id from SessionParticipant participant
                  where participant.professionalSession = session and participant.studentId = :studentId)
            """,
            countQuery = """
            select count(session) from ProfessionalSession session
            where session.archivedAt is null
              and exists (select participant.id from SessionParticipant participant
                  where participant.professionalSession = session and participant.studentId = :studentId)
            """)
    Page<ProfessionalSession> findHistoryCandidatesForStudent(@Param("studentId") UUID studentId,
                                                              Pageable pageable);

    @Query(value = """
            select session from ProfessionalSession session
            where session.archivedAt is null
              and session.sessionDate between :fromDate and :toDate
              and exists (select participant.id from SessionParticipant participant
                  where participant.professionalSession = session and participant.studentId = :studentId)
            """,
            countQuery = """
            select count(session) from ProfessionalSession session
            where session.archivedAt is null
              and session.sessionDate between :fromDate and :toDate
              and exists (select participant.id from SessionParticipant participant
                  where participant.professionalSession = session and participant.studentId = :studentId)
            """)
    Page<ProfessionalSession> findReportableCandidatesForStudent(
            @Param("studentId") UUID studentId,
            @Param("fromDate") LocalDate fromDate,
            @Param("toDate") LocalDate toDate,
            Pageable pageable);

    @Query(value = """
            select session from ProfessionalSession session
            where session.responsibleSpecialistId = :specialistId
              and session.archivedAt is null
              and session.sessionDate >= coalesce(:fromDate, session.sessionDate)
              and session.sessionDate <= coalesce(:toDate, session.sessionDate)
              and session.activityType = coalesce(:activityType, session.activityType)
              and exists (select participant.id from SessionParticipant participant
                  where participant.professionalSession = session and participant.studentId in :studentIds)
            """,
            countQuery = """
            select count(distinct session.id) from ProfessionalSession session
            where session.responsibleSpecialistId = :specialistId
              and session.archivedAt is null
              and session.sessionDate >= coalesce(:fromDate, session.sessionDate)
              and session.sessionDate <= coalesce(:toDate, session.sessionDate)
              and session.activityType = coalesce(:activityType, session.activityType)
              and exists (select participant.id from SessionParticipant participant
                  where participant.professionalSession = session and participant.studentId in :studentIds)
            """)
    Page<ProfessionalSession> findOwnedCandidatesForParticipantIds(
            @Param("specialistId") UUID specialistId,
            @Param("fromDate") LocalDate fromDate,
            @Param("toDate") LocalDate toDate,
            @Param("activityType") ActivityType activityType,
            @Param("studentIds") List<UUID> studentIds,
            Pageable pageable);

    Optional<ProfessionalSession> findByIdAndResponsibleSpecialistIdAndArchivedAtIsNull(
            UUID id, UUID responsibleSpecialistId);

    Optional<ProfessionalSession> findByIdAndArchivedAtIsNull(UUID id);

    @Lock(LockModeType.OPTIMISTIC_FORCE_INCREMENT)
    Optional<ProfessionalSession> findForUpdateByIdAndResponsibleSpecialistIdAndArchivedAtIsNull(
            UUID id, UUID responsibleSpecialistId);
}
