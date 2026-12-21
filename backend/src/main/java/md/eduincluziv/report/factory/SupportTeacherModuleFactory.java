package md.eduincluziv.report.factory;

import md.eduincluziv.report.domain.ReportType;
import md.eduincluziv.user.api.Role;
import md.eduincluziv.assessment.api.AssessmentReportStatisticsQuery;
import md.eduincluziv.session.api.SessionReportStatisticsQuery;
import org.springframework.stereotype.Component;

@Component
public final class SupportTeacherModuleFactory extends AbstractSpecialistModuleFactory {
    public SupportTeacherModuleFactory(AssessmentReportStatisticsQuery assessments, SessionReportStatisticsQuery sessions) {
        super(ReportType.SUPPORT_TEACHER, Role.SUPPORT_TEACHER, "Support teacher activity summary", assessments, sessions);
    }
}
