package md.eduincluziv.appointment.repository;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import md.eduincluziv.appointment.domain.AppointmentStatus;
import md.eduincluziv.appointment.entity.Appointment;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;

public interface AppointmentRepository extends JpaRepository<Appointment, UUID> {

    boolean existsByRecurrenceRule_IdAndOccurrenceLocalDateAndIdNot(
            UUID recurrenceRuleId, java.time.LocalDate occurrenceLocalDate, UUID appointmentId);

    @Query("select case when count(appointment) > 0 then true else false end from Appointment appointment "
            + "where appointment.responsibleSpecialistId = :specialistId "
            + "and appointment.status = :status and appointment.startsAt < :endsAt and appointment.endsAt > :startsAt")
    boolean existsScheduledOverlap(@Param("specialistId") UUID specialistId,
                                   @Param("startsAt") Instant startsAt,
                                   @Param("endsAt") Instant endsAt,
                                   @Param("status") AppointmentStatus status);

    @Query("select case when count(appointment) > 0 then true else false end from Appointment appointment "
            + "where appointment.responsibleSpecialistId = :specialistId "
            + "and appointment.id <> :excludedId and appointment.status = :status "
            + "and appointment.startsAt < :endsAt and appointment.endsAt > :startsAt")
    boolean existsScheduledOverlapExcluding(@Param("specialistId") UUID specialistId,
                                            @Param("startsAt") Instant startsAt,
                                            @Param("endsAt") Instant endsAt,
                                            @Param("excludedId") UUID excludedId,
                                            @Param("status") AppointmentStatus status);

    @Query(value = """
            select appointment from Appointment appointment
            where appointment.id = :appointmentId
              and appointment.responsibleSpecialistId = :specialistId
              and (appointment.student is null or exists (
                  select assignment.id from StudentSpecialistAssignment assignment
                  where assignment.student = appointment.student
                    and assignment.specialistUserId = :specialistId and assignment.revokedAt is null))
            """)
    Optional<Appointment> findAccessibleById(@Param("appointmentId") UUID appointmentId,
                                             @Param("specialistId") UUID specialistId);

    @Lock(LockModeType.OPTIMISTIC_FORCE_INCREMENT)
    @Query("select appointment from Appointment appointment where appointment.id = :appointmentId "
            + "and appointment.responsibleSpecialistId = :specialistId")
    Optional<Appointment> findForUpdate(@Param("appointmentId") UUID appointmentId,
                                        @Param("specialistId") UUID specialistId);

    @Query(value = """
            select appointment from Appointment appointment
            where appointment.responsibleSpecialistId = :specialistId
              and appointment.startsAt < :toInstant and appointment.endsAt > :fromInstant
              and (:includeCancelled = true or appointment.status = md.eduincluziv.appointment.domain.AppointmentStatus.SCHEDULED)
              and (appointment.student is null or exists (
                  select assignment.id from StudentSpecialistAssignment assignment
                  where assignment.student = appointment.student
                    and assignment.specialistUserId = :specialistId and assignment.revokedAt is null))
            """,
            countQuery = """
            select count(appointment) from Appointment appointment
            where appointment.responsibleSpecialistId = :specialistId
              and appointment.startsAt < :toInstant and appointment.endsAt > :fromInstant
              and (:includeCancelled = true or appointment.status = md.eduincluziv.appointment.domain.AppointmentStatus.SCHEDULED)
              and (appointment.student is null or exists (
                  select assignment.id from StudentSpecialistAssignment assignment
                  where assignment.student = appointment.student
                    and assignment.specialistUserId = :specialistId and assignment.revokedAt is null))
            """)
    Page<Appointment> findAccessibleInInterval(@Param("specialistId") UUID specialistId,
                                               @Param("fromInstant") Instant fromInstant,
                                               @Param("toInstant") Instant toInstant,
                                               @Param("includeCancelled") boolean includeCancelled,
                                               Pageable pageable);

    @Query(value = """
            select appointment from Appointment appointment
            where appointment.responsibleSpecialistId = :specialistId
              and appointment.status = md.eduincluziv.appointment.domain.AppointmentStatus.SCHEDULED
              and appointment.startsAt >= :fromInstant and appointment.startsAt < :toInstant
              and (appointment.student is null or exists (
                  select assignment.id from StudentSpecialistAssignment assignment
                  where assignment.student = appointment.student
                    and assignment.specialistUserId = :specialistId and assignment.revokedAt is null))
            """)
    Page<Appointment> findUpcoming(@Param("specialistId") UUID specialistId,
                                   @Param("fromInstant") Instant fromInstant,
                                   @Param("toInstant") Instant toInstant,
                                   Pageable pageable);

    @Query("select appointment from Appointment appointment "
            + "where appointment.responsibleSpecialistId = :specialistId "
            + "and appointment.status = md.eduincluziv.appointment.domain.AppointmentStatus.SCHEDULED "
            + "and appointment.startsAt >= :fromInstant "
            + "and (appointment.student is null or exists (select assignment.id from StudentSpecialistAssignment assignment "
            + "where assignment.student = appointment.student and assignment.specialistUserId = :specialistId "
            + "and assignment.revokedAt is null)) "
            + "order by appointment.startsAt asc, appointment.id asc")
    List<Appointment> findNextAuthorizedUpcoming(@Param("specialistId") UUID specialistId,
                                                  @Param("fromInstant") Instant fromInstant,
                                                  Pageable pageable);
}
