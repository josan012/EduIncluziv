package md.eduincluziv.auth.entity;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.persistence.FetchType;
import jakarta.persistence.ManyToOne;
import org.junit.jupiter.api.Test;

class AuthEntityFetchMappingTest {

    @Test
    void tokenAndRecoveryCodeUserReferencesAreLazy() throws NoSuchFieldException {
        ManyToOne tokenUser = AuthActionToken.class.getDeclaredField("user").getAnnotation(ManyToOne.class);
        ManyToOne recoveryUser = MfaRecoveryCode.class.getDeclaredField("user").getAnnotation(ManyToOne.class);

        assertThat(tokenUser.fetch()).isEqualTo(FetchType.LAZY);
        assertThat(recoveryUser.fetch()).isEqualTo(FetchType.LAZY);
    }
}
