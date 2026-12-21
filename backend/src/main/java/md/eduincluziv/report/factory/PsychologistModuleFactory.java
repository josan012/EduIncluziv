package md.eduincluziv.report.factory;

import md.eduincluziv.report.domain.ReportType;
import md.eduincluziv.user.api.Role;
import md.eduincluziv.assessment.api.AssessmentReportStatisticsQuery;
import md.eduincluziv.session.api.SessionReportStatisticsQuery;
import org.springframework.stereotype.Component;

@Component
public final class PsychologistModuleFactory extends AbstractSpecialistModuleFactory {
    public PsychologistModuleFactory(AssessmentReportStatisticsQuery assessments, SessionReportStatisticsQuery sessions) {
        super(ReportType.PSYCHOLOGICAL, Role.PSYCHOLOGIST, "Psychological activity summary", assessments, sessions);
    }
}
