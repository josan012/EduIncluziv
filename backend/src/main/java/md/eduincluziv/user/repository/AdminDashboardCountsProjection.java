package md.eduincluziv.user.repository;
public interface AdminDashboardCountsProjection {
    long getRegisteredAccounts();
    long getSuspendedAccounts();
    long getAwaitingRoleAssignment();
    long getAdministrators();
    long getPsychologists();
    long getPsychopedagogues();
    long getSupportTeachers();
    long getUsersWithoutRole();
}
