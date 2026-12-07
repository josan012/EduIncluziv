package md.eduincluziv.session.validator;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.UUID;
import md.eduincluziv.common.exception.ApiException;
import md.eduincluziv.session.domain.SessionType;
import org.junit.jupiter.api.Test;

class ProfessionalSessionValidatorTest {

    private final ProfessionalSessionValidator validator = new ProfessionalSessionValidator();
    private final UUID first = UUID.randomUUID();
    private final UUID second = UUID.randomUUID();

    @Test
    void validatesIndividualAndGroupCardinalityAndDistinctParticipants() {
        assertThatCode(() -> validator.validate(SessionType.INDIVIDUAL, 30, List.of(first))).doesNotThrowAnyException();
        assertThatCode(() -> validator.validate(SessionType.GROUP, 30, List.of(first, second))).doesNotThrowAnyException();
        assertThatThrownBy(() -> validator.validate(SessionType.INDIVIDUAL, 30, List.of()))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> validator.validate(SessionType.INDIVIDUAL, 30, List.of(first, second)))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> validator.validate(SessionType.GROUP, 30, List.of(first)))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> validator.validate(SessionType.GROUP, 30, List.of(first, first)))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> validator.validate(SessionType.INDIVIDUAL, 0, List.of(first)))
                .isInstanceOf(ApiException.class);
    }
}
