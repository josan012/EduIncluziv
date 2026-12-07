package md.eduincluziv.session.repository;

import java.util.UUID;

public record ReportSessionCount(UUID studentId, long count) { }
