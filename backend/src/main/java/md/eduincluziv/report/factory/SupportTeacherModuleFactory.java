package md.eduincluziv.report.factory;

import md.eduincluziv.report.domain.ReportType;
import md.eduincluziv.user.domain.Role;
import md.eduincluziv.assessment.repository.AssessmentRepository;
import md.eduincluziv.session.repository.ProfessionalSessionRepository;
import org.springframework.stereotype.Component;

@Component
public final class SupportTeacherModuleFactory extends AbstractSpecialistModuleFactory {
    public SupportTeacherModuleFactory(AssessmentRepository assessments, ProfessionalSessionRepository sessions) {
        super(ReportType.SUPPORT_TEACHER, Role.SUPPORT_TEACHER, "Support teacher activity summary", assessments, sessions);
    }
}
