package md.eduincluziv.report.factory;

import md.eduincluziv.report.domain.ReportType;
import md.eduincluziv.user.domain.Role;
import md.eduincluziv.assessment.repository.AssessmentRepository;
import md.eduincluziv.session.repository.ProfessionalSessionRepository;
import org.springframework.stereotype.Component;

@Component
public final class InstitutionalModuleFactory extends AbstractSpecialistModuleFactory {
    public InstitutionalModuleFactory(AssessmentRepository assessments, ProfessionalSessionRepository sessions) {
        super(ReportType.INSTITUTIONAL, Role.ADMIN, "Institutional activity summary", assessments, sessions);
    }
}
