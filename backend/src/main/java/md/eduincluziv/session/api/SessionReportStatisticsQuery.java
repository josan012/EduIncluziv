package md.eduincluziv.session.api;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import md.eduincluziv.common.security.ActorIdentity;

/** Session-owned aggregate queries consumed by existing report generation. */
public interface SessionReportStatisticsQuery {
    long countReportableByStudentAndPeriod(ActorIdentity actor, UUID studentId, LocalDate fromDate, LocalDate toDate);

    Map<UUID, Long> countForStudentsAndPeriod(ActorIdentity actor, List<UUID> studentIds,
                                              LocalDate fromDate, LocalDate toDate);
}
