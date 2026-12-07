package md.eduincluziv.report.dto;

import java.util.UUID;

public record ReportStudentOptionResponse(UUID id, String firstName, String lastName, String registrationCode) { }
