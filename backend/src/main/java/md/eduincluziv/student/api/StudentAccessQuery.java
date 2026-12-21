package md.eduincluziv.student.api;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import md.eduincluziv.common.security.ActorIdentity;
import md.eduincluziv.user.api.Role;

/** Student-owned role, assignment, and minimal student identity operations. */
public interface StudentAccessQuery {

    Role requireProfessional(ActorIdentity actor);

    void requireAssignedStudent(ActorIdentity actor, UUID studentId);

    void requireAssignedStudentForMutation(ActorIdentity actor, UUID studentId);

    Optional<StudentAccessSummary> findActiveAssignedStudentForMutation(ActorIdentity actor, UUID studentId);

    Set<UUID> findAssignedStudentIds(ActorIdentity actor, Collection<UUID> studentIds);

    /** Checks non-revoked assignments for historical/report scopes, including archived students. */
    boolean areAllAssignmentsActive(ActorIdentity actor, Collection<UUID> studentIds);

    void requireSessionStudentScope(ActorIdentity actor, Collection<UUID> studentIds,
                                    UUID responsibleSpecialistId);

    void requireSessionStudentScopeForMutation(ActorIdentity actor, Collection<UUID> studentIds,
                                               UUID responsibleSpecialistId);

    List<StudentAccessSummary> findActiveSessionStudentsForWrite(ActorIdentity actor,
                                                                 Collection<UUID> studentIds);

    List<StudentAccessSummary> findSessionParticipantSummaries(ActorIdentity actor,
                                                               Collection<UUID> studentIds,
                                                               UUID responsibleSpecialistId);

    List<StudentAccessSummary> findAssignedSummaries(ActorIdentity actor, Collection<UUID> studentIds);
}
