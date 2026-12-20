package md.eduincluziv.architecture;

import java.util.Map;

/** Mirrors the Phase C logical ownership matrix for checks that cannot be inferred from Java types. */
final class DatabaseOwnershipMatrix {
    private static final Map<String, String> TABLE_OWNERS = Map.ofEntries(
            Map.entry("user_accounts", "user"),
            Map.entry("auth_action_tokens", "auth"),
            Map.entry("mfa_credentials", "auth"),
            Map.entry("mfa_recovery_codes", "auth"),
            Map.entry("audit_events", "audit"),
            Map.entry("spring_session", "security"),
            Map.entry("spring_session_attributes", "security"),
            Map.entry("school_classes", "student"),
            Map.entry("students", "student"),
            Map.entry("student_specialist_assignments", "student"),
            Map.entry("assessments", "assessment"),
            Map.entry("professional_sessions", "session"),
            Map.entry("session_participants", "session"),
            Map.entry("recurrence_rules", "appointment"),
            Map.entry("appointments", "appointment"),
            Map.entry("education_plans", "educationplan"),
            Map.entry("objectives", "educationplan"),
            Map.entry("progress_entries", "educationplan"),
            Map.entry("documents", "document"),
            Map.entry("reports", "report"),
            Map.entry("blog_posts", "blog"),
            Map.entry("blog_post_visible_roles", "blog"),
            Map.entry("blog_attachments", "blog"),
            Map.entry("regulations", "regulation"),
            Map.entry("regulation_visible_roles", "regulation"),
            Map.entry("notifications", "notification"));

    private DatabaseOwnershipMatrix() {
    }

    static Map<String, String> tables() {
        return TABLE_OWNERS;
    }
}
