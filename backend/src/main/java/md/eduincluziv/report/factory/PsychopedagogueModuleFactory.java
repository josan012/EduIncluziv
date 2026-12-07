package md.eduincluziv.report.factory;

import md.eduincluziv.report.domain.ReportType;
import md.eduincluziv.user.domain.Role;
import md.eduincluziv.assessment.repository.AssessmentRepository;
import md.eduincluziv.session.repository.ProfessionalSessionRepository;
import org.springframework.stereotype.Component;

@Component
public final class PsychopedagogueModuleFactory extends AbstractSpecialistModuleFactory {
    public PsychopedagogueModuleFactory(AssessmentRepository assessments, ProfessionalSessionRepository sessions) {
        super(ReportType.PSYCHOPEDAGOGICAL, Role.PSYCHOPEDAGOGUE, "Psychopedagogical activity summary", assessments, sessions);
    }
}
