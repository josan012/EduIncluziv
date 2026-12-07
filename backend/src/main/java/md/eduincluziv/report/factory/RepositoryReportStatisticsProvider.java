package md.eduincluziv.report.factory;

import java.util.UUID;
import java.util.List;
import java.util.HashMap;
import java.util.Map;
import md.eduincluziv.assessment.repository.AssessmentRepository;
import md.eduincluziv.report.domain.ReportInterval;
import md.eduincluziv.report.domain.ReportStatistics;
import md.eduincluziv.report.domain.ReportType;
import md.eduincluziv.session.repository.ProfessionalSessionRepository;

public final class RepositoryReportStatisticsProvider implements ReportStatisticsProvider {
    private final ReportType type;
    private final AssessmentRepository assessments;
    private final ProfessionalSessionRepository sessions;
    public RepositoryReportStatisticsProvider(ReportType type, AssessmentRepository assessments,
                                               ProfessionalSessionRepository sessions) {
        this.type = type; this.assessments = assessments; this.sessions = sessions;
    }
    public RepositoryReportStatisticsProvider(ReportType type) { this(type, null, null); }
    @Override public ReportType reportType() { return type; }
    @Override public ReportStatistics calculate(UUID specialistId, UUID studentId, ReportInterval interval) {
        if (assessments == null || sessions == null) throw new IllegalStateException("Statistics repositories are not configured.");
        long assessmentCount = type == ReportType.PSYCHOLOGICAL || type == ReportType.PSYCHOPEDAGOGICAL
                ? assessments.countReportableByStudentAndPeriod(studentId, specialistId, interval.startDate(), interval.endDate()) : 0;
        long sessionCount = type == ReportType.PSYCHOLOGICAL || type == ReportType.PSYCHOPEDAGOGICAL
                || type == ReportType.SUPPORT_TEACHER
                ? sessions.countReportableByStudentAndPeriod(studentId, specialistId, interval.startDate(), interval.endDate()) : 0;
        return new ReportStatistics(assessmentCount, sessionCount);
    }

    @Override public Map<UUID, ReportStatistics> calculateForStudents(List<UUID> studentIds, ReportInterval interval) {
        if (assessments == null || sessions == null) throw new IllegalStateException("Statistics repositories are not configured.");
        Map<UUID, Long> assessmentCounts = new HashMap<>();
        Map<UUID, Long> sessionCounts = new HashMap<>();
        if (type == ReportType.PSYCHOLOGICAL || type == ReportType.PSYCHOPEDAGOGICAL) {
            assessments.countForStudentsAndPeriod(studentIds, interval.startDate(), interval.endDate())
                    .forEach(result -> assessmentCounts.put(result.studentId(), result.count()));
        }
        if (type == ReportType.PSYCHOLOGICAL || type == ReportType.PSYCHOPEDAGOGICAL
                || type == ReportType.SUPPORT_TEACHER) {
            sessions.countForStudentsAndPeriod(studentIds, interval.startDate(), interval.endDate())
                    .forEach(result -> sessionCounts.put(result.studentId(), result.count()));
        }
        Map<UUID, ReportStatistics> results = new HashMap<>();
        for (UUID studentId : studentIds) {
            results.put(studentId, new ReportStatistics(assessmentCounts.getOrDefault(studentId, 0L),
                    sessionCounts.getOrDefault(studentId, 0L)));
        }
        return Map.copyOf(results);
    }
}
