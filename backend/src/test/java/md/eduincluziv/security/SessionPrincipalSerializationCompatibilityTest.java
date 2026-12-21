package md.eduincluziv.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.Serializable;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import javax.tools.ToolProvider;
import md.eduincluziv.user.api.Role;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.serializer.support.DeserializingConverter;
import org.springframework.core.serializer.support.SerializingConverter;

class SessionPrincipalSerializationCompatibilityTest {

    @TempDir
    Path temporaryDirectory;

    @Test
    void currentPrincipalRoundTripsButPreRoleMoveSpringSessionBytesAreIncompatible() throws Exception {
        AuthenticatedUser current = new AuthenticatedUser(UUID.randomUUID(), "user@example.org", "User", "",
                Role.PSYCHOLOGIST);
        SerializingConverter serializer = new SerializingConverter();
        DeserializingConverter deserializer = new DeserializingConverter();

        Object currentRoundTrip = deserializer.convert(serializer.convert(current));

        assertThat(currentRoundTrip).isEqualTo(current);
        byte[] e1SessionPrincipal = serializeHistoricalPrincipal(serializer, "e1",
                "md.eduincluziv.user.api", current.id());
        Object e1RoundTrip = deserializer.convert(e1SessionPrincipal);
        assertThat(e1RoundTrip).isInstanceOf(AuthenticatedUser.class);
        assertThat(((AuthenticatedUser) e1RoundTrip).id()).isEqualTo(current.id());

        byte[] preE1SessionPrincipal = serializeHistoricalPrincipal(serializer, "pre-e1",
                "md.eduincluziv.user.domain", current.id());

        assertThatThrownBy(() -> deserializer.convert(preE1SessionPrincipal))
                .hasRootCauseInstanceOf(ClassNotFoundException.class);
    }

    private byte[] serializeHistoricalPrincipal(SerializingConverter serializer, String fixtureName,
                                                String rolePackage, UUID userId) throws Exception {
        Path sourceRoot = temporaryDirectory.resolve(fixtureName + "-src");
        String rolePath = rolePackage.replace('.', '/') + "/Role.java";
        Path roleSource = sourceRoot.resolve(rolePath);
        Path principalSource = sourceRoot.resolve("md/eduincluziv/security/AuthenticatedUser.java");
        Files.createDirectories(roleSource.getParent());
        Files.createDirectories(principalSource.getParent());
        Files.writeString(roleSource, """
                package %s;
                public enum Role { ADMIN, PSYCHOLOGIST, PSYCHOPEDAGOGUE, SUPPORT_TEACHER, NO_ROLE }
                """.formatted(rolePackage));
        Files.writeString(principalSource, """
                package md.eduincluziv.security;
                import java.io.Serializable;
                import java.util.UUID;
                import %s.Role;
                public record AuthenticatedUser(UUID id, String email, String displayName,
                                                String passwordHash, Role role) implements Serializable { }
                """.formatted(rolePackage));
        Path compiled = temporaryDirectory.resolve(fixtureName + "-classes");
        Files.createDirectories(compiled);
        int compileResult = ToolProvider.getSystemJavaCompiler().run(null, null, null,
                "-d", compiled.toString(), roleSource.toString(), principalSource.toString());
        assertThat(compileResult).isZero();

        try (URLClassLoader loader = new URLClassLoader(new java.net.URL[]{compiled.toUri().toURL()}, null)) {
            Class<?> roleClass = Class.forName(rolePackage + ".Role", true, loader);
            Class<?> principalClass = Class.forName("md.eduincluziv.security.AuthenticatedUser", true, loader);
            @SuppressWarnings({"unchecked", "rawtypes"})
            Object role = Enum.valueOf((Class<? extends Enum>) roleClass, "PSYCHOLOGIST");
            Object principal = principalClass.getConstructor(UUID.class, String.class, String.class, String.class,
                    roleClass).newInstance(userId, "legacy@example.org", "Legacy", "", role);
            return (byte[]) serializer.convert(principal);
        }
    }
}
