package md.eduincluziv.session.mapper;

import java.util.List;
import md.eduincluziv.session.dto.ProfessionalSessionResponse;
import md.eduincluziv.session.dto.SessionParticipantResponse;
import md.eduincluziv.session.entity.ProfessionalSession;
import md.eduincluziv.session.repository.SessionParticipantReference;
import md.eduincluziv.student.entity.Student;
import org.springframework.stereotype.Component;

@Component
public class ProfessionalSessionMapper {

    public ProfessionalSessionResponse toResponse(ProfessionalSession session,
                                                   List<SessionParticipantResponse> participants) {
        List<SessionParticipantResponse> safeParticipants = List.copyOf(participants);
        return new ProfessionalSessionResponse(session.getId(), session.getResponsibleSpecialistId(),
                session.getSessionType(), session.getActivityType(), session.getSessionDate(), session.getStartTime(),
                session.getDurationMinutes(), session.getSubject(), session.getTeacherName(), session.getTopic(),
                session.getDescription(), session.getProfessionalObservations(),
                safeParticipants.stream().map(SessionParticipantResponse::id).toList(), safeParticipants,
                session.getArchivedAt(), session.getCreatedAt(), session.getUpdatedAt(), session.getVersion());
    }

    public SessionParticipantResponse toParticipantResponse(Student student) {
        return new SessionParticipantResponse(student.getId(), student.getFirstName(), student.getLastName(),
                student.getRegistrationCode());
    }

    public SessionParticipantResponse toParticipantResponse(SessionParticipantReference participant) {
        return new SessionParticipantResponse(participant.studentId(), participant.firstName(),
                participant.lastName(), participant.registrationCode());
    }
}
