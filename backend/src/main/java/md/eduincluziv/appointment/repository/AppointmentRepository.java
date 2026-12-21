package md.eduincluziv.appointment.repository;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import md.eduincluziv.appointment.domain.AppointmentStatus;
import md.eduincluziv.appointment.entity.Appointment;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;

public interface AppointmentRepository extends JpaRepository<Appointment, UUID> {

    boolean existsByRecurrenceRule_IdAndOccurrenceLocalDateAndIdNot(
            UUID recurrenceRuleId, LocalDate occurrenceLocalDate, UUID appointmentId);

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

    Optional<Appointment> findByIdAndResponsibleSpecialistId(UUID appointmentId, UUID specialistId);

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
            """,
            countQuery = """
            select count(appointment) from Appointment appointment
            where appointment.responsibleSpecialistId = :specialistId
              and appointment.startsAt < :toInstant and appointment.endsAt > :fromInstant
              and (:includeCancelled = true or appointment.status = md.eduincluziv.appointment.domain.AppointmentStatus.SCHEDULED)
            """)
    Page<Appointment> findIntervalCandidates(@Param("specialistId") UUID specialistId,
                                             @Param("fromInstant") Instant fromInstant,
                                             @Param("toInstant") Instant toInstant,
                                             @Param("includeCancelled") boolean includeCancelled,
                                             Pageable pageable);

    @Query(value = """
            select appointment from Appointment appointment
            where appointment.responsibleSpecialistId = :specialistId
              and appointment.status = md.eduincluziv.appointment.domain.AppointmentStatus.SCHEDULED
              and appointment.startsAt >= :fromInstant and appointment.startsAt < :toInstant
            """,
            countQuery = """
            select count(appointment) from Appointment appointment
            where appointment.responsibleSpecialistId = :specialistId
              and appointment.status = md.eduincluziv.appointment.domain.AppointmentStatus.SCHEDULED
              and appointment.startsAt >= :fromInstant and appointment.startsAt < :toInstant
            """)
    Page<Appointment> findUpcomingCandidates(@Param("specialistId") UUID specialistId,
                                             @Param("fromInstant") Instant fromInstant,
                                             @Param("toInstant") Instant toInstant,
                                             Pageable pageable);

    @Query("select appointment from Appointment appointment "
            + "where appointment.responsibleSpecialistId = :specialistId "
            + "and appointment.status = md.eduincluziv.appointment.domain.AppointmentStatus.SCHEDULED "
            + "and appointment.startsAt >= :fromInstant")
    Page<Appointment> findUpcomingCandidatesFrom(@Param("specialistId") UUID specialistId,
                                                 @Param("fromInstant") Instant fromInstant,
                                                 Pageable pageable);
}
