package md.eduincluziv.session.repository;

import java.time.LocalDate;
import java.util.UUID;
import java.util.List;
import md.eduincluziv.session.domain.ActivityType;
import md.eduincluziv.session.domain.SessionType;
import md.eduincluziv.session.entity.ProfessionalSession;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;

public interface ProfessionalSessionRepository extends JpaRepository<ProfessionalSession, UUID> {

    @Query("select count(distinct session.id) from ProfessionalSession session "
            + "join SessionParticipant participant on participant.professionalSession = session "
            + "where participant.student.id = :studentId and session.archivedAt is null "
            + "and session.sessionDate between :fromDate and :toDate "
            + "and not exists (select otherParticipant.id from SessionParticipant otherParticipant "
            + "where otherParticipant.professionalSession = session and not exists "
            + "(select assignment.id from StudentSpecialistAssignment assignment where assignment.student = otherParticipant.student "
            + "and assignment.specialistUserId = :specialistId and assignment.revokedAt is null))")
    long countReportableByStudentAndPeriod(@Param("studentId") UUID studentId, @Param("specialistId") UUID specialistId,
            @Param("fromDate") LocalDate fromDate, @Param("toDate") LocalDate toDate);

    @Query("select new md.eduincluziv.session.repository.ReportSessionCount(participant.student.id, count(distinct session.id)) "
            + "from ProfessionalSession session join SessionParticipant participant "
            + "on participant.professionalSession = session where participant.student.id in :studentIds "
            + "and session.archivedAt is null and session.sessionDate between :fromDate and :toDate "
            + "and not exists (select otherParticipant.id from SessionParticipant otherParticipant "
            + "where otherParticipant.professionalSession = session and otherParticipant.student.id not in :studentIds) "
            + "group by participant.student.id")
    List<ReportSessionCount> countForStudentsAndPeriod(@Param("studentIds") List<UUID> studentIds,
            @Param("fromDate") LocalDate fromDate, @Param("toDate") LocalDate toDate);

    @Query(value = """
            select session from ProfessionalSession session
            where session.responsibleSpecialistId = :specialistId
              and session.archivedAt is null
              and session.sessionDate >= coalesce(:fromDate, session.sessionDate)
              and session.sessionDate <= coalesce(:toDate, session.sessionDate)
              and session.activityType = coalesce(:activityType, session.activityType)
              and (:includeUnassignedParticipants = true or not exists (select participant.id from SessionParticipant participant
                  where participant.professionalSession = session and not exists (
                      select assignment.id from StudentSpecialistAssignment assignment
                      where assignment.student = participant.student
                        and assignment.specialistUserId = :specialistId and assignment.revokedAt is null)))
            """,
            countQuery = """
            select count(session) from ProfessionalSession session
            where session.responsibleSpecialistId = :specialistId
              and session.archivedAt is null
              and session.sessionDate >= coalesce(:fromDate, session.sessionDate)
              and session.sessionDate <= coalesce(:toDate, session.sessionDate)
              and session.activityType = coalesce(:activityType, session.activityType)
              and (:includeUnassignedParticipants = true or not exists (select participant.id from SessionParticipant participant
                  where participant.professionalSession = session and not exists (
                      select assignment.id from StudentSpecialistAssignment assignment
                      where assignment.student = participant.student
                        and assignment.specialistUserId = :specialistId and assignment.revokedAt is null)))
            """)
    Page<ProfessionalSession> findOwnedSessions(
            @Param("specialistId") UUID specialistId,
            @Param("fromDate") LocalDate fromDate,
            @Param("toDate") LocalDate toDate,
            @Param("activityType") ActivityType activityType,
            @Param("includeUnassignedParticipants") boolean includeUnassignedParticipants,
            Pageable pageable);

    @Query(value = """
            select session from ProfessionalSession session
            where session.archivedAt is null
              and exists (select participant.id from SessionParticipant participant
                  where participant.professionalSession = session and participant.student.id = :studentId)
              and not exists (select participant.id from SessionParticipant participant
                  where participant.professionalSession = session and not exists (
                      select assignment.id from StudentSpecialistAssignment assignment
                      where assignment.student = participant.student
                        and assignment.specialistUserId = :specialistId and assignment.revokedAt is null))
            """,
            countQuery = """
            select count(session) from ProfessionalSession session
            where session.archivedAt is null
              and exists (select participant.id from SessionParticipant participant
                  where participant.professionalSession = session and participant.student.id = :studentId)
              and not exists (select participant.id from SessionParticipant participant
                  where participant.professionalSession = session and not exists (
                      select assignment.id from StudentSpecialistAssignment assignment
                      where assignment.student = participant.student
                        and assignment.specialistUserId = :specialistId and assignment.revokedAt is null))
            """)
    Page<ProfessionalSession> findAccessibleHistoryForStudent(
            @Param("specialistId") UUID specialistId, @Param("studentId") UUID studentId, Pageable pageable);

    java.util.Optional<ProfessionalSession> findByIdAndResponsibleSpecialistIdAndArchivedAtIsNull(
            UUID id, UUID responsibleSpecialistId);

    java.util.Optional<ProfessionalSession> findByIdAndArchivedAtIsNull(UUID id);

    @Lock(LockModeType.OPTIMISTIC_FORCE_INCREMENT)
    java.util.Optional<ProfessionalSession> findForUpdateByIdAndResponsibleSpecialistIdAndArchivedAtIsNull(
            UUID id, UUID responsibleSpecialistId);

    @Query("""
            select new md.eduincluziv.session.repository.SessionStatisticsAggregate(
                   count(distinct session.id),
                   count(distinct case when session.sessionType = :individual then session.id else null end),
                   count(distinct case when session.sessionType = :group then session.id else null end),
                   count(distinct participant.student.id),
                   count(participant.id))
            from ProfessionalSession session
            left join SessionParticipant participant on participant.professionalSession = session
            where session.responsibleSpecialistId = :specialistId
              and session.archivedAt is null
              and session.sessionDate >= coalesce(:fromDate, session.sessionDate)
              and session.sessionDate <= coalesce(:toDate, session.sessionDate)
              and session.activityType = coalesce(:activityType, session.activityType)
              and (:includeUnassignedParticipants = true or not exists (select scopedParticipant.id from SessionParticipant scopedParticipant
                  where scopedParticipant.professionalSession = session and not exists (
                      select assignment.id from StudentSpecialistAssignment assignment
                      where assignment.student = scopedParticipant.student
                        and assignment.specialistUserId = :specialistId and assignment.revokedAt is null)))
            """)
    SessionStatisticsAggregate calculateStatistics(
            @Param("specialistId") UUID specialistId,
            @Param("fromDate") LocalDate fromDate,
            @Param("toDate") LocalDate toDate,
            @Param("activityType") ActivityType activityType,
            @Param("includeUnassignedParticipants") boolean includeUnassignedParticipants,
            @Param("individual") SessionType individual,
            @Param("group") SessionType group);
}
