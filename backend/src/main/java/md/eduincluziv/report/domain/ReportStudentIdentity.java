package md.eduincluziv.report.domain;

import java.util.UUID;

public record ReportStudentIdentity(UUID id, String firstName, String lastName, String registrationCode) { }
