package md.eduincluziv.session.mapper;

import java.util.List;
import md.eduincluziv.session.dto.ProfessionalSessionResponse;
import md.eduincluziv.session.dto.SessionParticipantResponse;
import md.eduincluziv.session.entity.ProfessionalSession;
import md.eduincluziv.student.api.StudentAccessSummary;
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

    public SessionParticipantResponse toParticipantResponse(StudentAccessSummary student) {
        return new SessionParticipantResponse(student.id(), student.firstName(), student.lastName(),
                student.registrationCode());
    }
}
