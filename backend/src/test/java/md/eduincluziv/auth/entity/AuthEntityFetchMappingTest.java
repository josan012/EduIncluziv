package md.eduincluziv.auth.entity;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.persistence.Column;
import org.junit.jupiter.api.Test;

class AuthEntityFetchMappingTest {

    @Test
    void authOwnedEntitiesStoreStableUserIdentifiersWithoutJpaAssociations() throws NoSuchFieldException {
        assertUserIdColumn(AuthActionToken.class.getDeclaredField("userId"));
        assertUserIdColumn(MfaCredential.class.getDeclaredField("userId"));
        assertUserIdColumn(MfaRecoveryCode.class.getDeclaredField("userId"));
    }

    private static void assertUserIdColumn(java.lang.reflect.Field field) {
        Column column = field.getAnnotation(Column.class);
        assertThat(field.getType()).isEqualTo(java.util.UUID.class);
        assertThat(column.name()).isEqualTo("user_id");
        assertThat(column.nullable()).isFalse();
    }
}
