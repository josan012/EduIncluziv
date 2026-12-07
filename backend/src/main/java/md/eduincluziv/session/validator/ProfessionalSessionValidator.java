package md.eduincluziv.session.validator;

import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import md.eduincluziv.common.exception.ApiException;
import md.eduincluziv.session.domain.SessionType;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

@Component
public class ProfessionalSessionValidator {

    public void validate(SessionType sessionType, int durationMinutes, List<UUID> participantIds) {
        if (sessionType == null || durationMinutes <= 0 || participantIds == null || participantIds.isEmpty()) {
            throw invalid("Session type, positive duration, and participants are required.");
        }
        if (new HashSet<>(participantIds).size() != participantIds.size()) {
            throw invalid("Duplicate session participants are not allowed.");
        }
        if (sessionType == SessionType.INDIVIDUAL && participantIds.size() != 1) {
            throw invalid("An individual session must have exactly one participant.");
        }
        if (sessionType == SessionType.GROUP && participantIds.size() < 2) {
            throw invalid("A group session must have at least two participants.");
        }
    }

    private ApiException invalid(String detail) {
        return new ApiException(HttpStatus.BAD_REQUEST, "INVALID_SESSION", detail);
    }
}
