package md.eduincluziv.report.domain;

import java.util.UUID;
import md.eduincluziv.common.security.ActorIdentity;
import md.eduincluziv.user.api.Role;

public record ReportDataContext(ActorIdentity actor, Role currentRole, UUID studentId, ReportType type,
                               ReportPeriod period, ReportInterval interval) { }
