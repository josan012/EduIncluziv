package md.eduincluziv.report.factory;

import java.util.UUID;
import java.util.List;
import java.util.HashMap;
import java.util.Map;
import md.eduincluziv.assessment.api.AssessmentReportStatisticsQuery;
import md.eduincluziv.common.security.ActorIdentity;
import md.eduincluziv.report.domain.ReportInterval;
import md.eduincluziv.report.domain.ReportStatistics;
import md.eduincluziv.report.domain.ReportType;
import md.eduincluziv.session.api.SessionReportStatisticsQuery;

public final class RepositoryReportStatisticsProvider implements ReportStatisticsProvider {
    private final ReportType type;
    private final AssessmentReportStatisticsQuery assessments;
    private final SessionReportStatisticsQuery sessions;
    public RepositoryReportStatisticsProvider(ReportType type, AssessmentReportStatisticsQuery assessments,
                                               SessionReportStatisticsQuery sessions) {
        this.type = type; this.assessments = assessments; this.sessions = sessions;
    }
    @Override public ReportType reportType() { return type; }
    @Override public ReportStatistics calculate(UUID specialistId, UUID studentId, ReportInterval interval) {
        if (assessments == null || sessions == null) throw new IllegalStateException("Statistics repositories are not configured.");
        ActorIdentity actor = () -> specialistId;
        long assessmentCount = type == ReportType.PSYCHOLOGICAL || type == ReportType.PSYCHOPEDAGOGICAL
                ? assessments.countReportableByStudentAndPeriod(actor, studentId, interval.startDate(), interval.endDate()) : 0;
        long sessionCount = type == ReportType.PSYCHOLOGICAL || type == ReportType.PSYCHOPEDAGOGICAL
                || type == ReportType.SUPPORT_TEACHER
                ? sessions.countReportableByStudentAndPeriod(actor, studentId, interval.startDate(), interval.endDate()) : 0;
        return new ReportStatistics(assessmentCount, sessionCount);
    }

    @Override public Map<UUID, ReportStatistics> calculateForStudents(ActorIdentity actor,
                                                                       List<UUID> studentIds,
                                                                       ReportInterval interval) {
        if (assessments == null || sessions == null) throw new IllegalStateException("Statistics repositories are not configured.");
        Map<UUID, Long> assessmentCounts = type == ReportType.PSYCHOLOGICAL || type == ReportType.PSYCHOPEDAGOGICAL
                ? assessments.countForStudentsAndPeriod(actor, studentIds, interval.startDate(), interval.endDate())
                : Map.of();
        Map<UUID, Long> sessionCounts = type == ReportType.PSYCHOLOGICAL || type == ReportType.PSYCHOPEDAGOGICAL
                || type == ReportType.SUPPORT_TEACHER
                ? sessions.countForStudentsAndPeriod(actor, studentIds, interval.startDate(), interval.endDate())
                : Map.of();
        Map<UUID, ReportStatistics> results = new HashMap<>();
        for (UUID studentId : studentIds) {
            results.put(studentId, new ReportStatistics(assessmentCounts.getOrDefault(studentId, 0L),
                    sessionCounts.getOrDefault(studentId, 0L)));
        }
        return Map.copyOf(results);
    }
}
