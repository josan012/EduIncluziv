package md.eduincluziv.user.api;

/** User-owned, duplicate-safe initial administrator bootstrap operation. */
public interface AdministratorBootstrapOperations {
    void createInitialAdministrator(String email, String password);
}
