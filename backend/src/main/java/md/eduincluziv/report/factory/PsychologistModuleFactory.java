package md.eduincluziv.report.factory;

import md.eduincluziv.report.domain.ReportType;
import md.eduincluziv.user.domain.Role;
import md.eduincluziv.assessment.repository.AssessmentRepository;
import md.eduincluziv.session.repository.ProfessionalSessionRepository;
import org.springframework.stereotype.Component;

@Component
public final class PsychologistModuleFactory extends AbstractSpecialistModuleFactory {
    public PsychologistModuleFactory(AssessmentRepository assessments, ProfessionalSessionRepository sessions) {
        super(ReportType.PSYCHOLOGICAL, Role.PSYCHOLOGIST, "Psychological activity summary", assessments, sessions);
    }
}
