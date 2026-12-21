package md.eduincluziv.report.factory;

import java.util.UUID;
import java.util.List;
import java.util.Map;
import md.eduincluziv.common.security.ActorIdentity;
import md.eduincluziv.report.domain.ReportInterval;
import md.eduincluziv.report.domain.ReportStatistics;

public interface ReportStatisticsProvider {
    md.eduincluziv.report.domain.ReportType reportType();
    ReportStatistics calculate(UUID specialistId, UUID studentId, ReportInterval interval);
    Map<UUID, ReportStatistics> calculateForStudents(ActorIdentity actor, List<UUID> studentIds,
                                                     ReportInterval interval);
}
