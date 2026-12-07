package md.eduincluziv.report.domain;

import java.util.UUID;
import md.eduincluziv.security.AuthenticatedUser;

public record ReportDataContext(AuthenticatedUser actor, UUID studentId, ReportType type,
                               ReportPeriod period, ReportInterval interval) { }
