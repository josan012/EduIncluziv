package md.eduincluziv.student.api;

import java.util.UUID;

/** Minimal student identity data for authorized feature-module responses. */
public record StudentAccessSummary(UUID id, String firstName, String lastName, String registrationCode) {
}
