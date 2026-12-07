package md.eduincluziv.session.dto;

import java.math.BigDecimal;

public record SessionStatisticsResponse(
        long numberOfSessions,
        long numberOfIndividualSessions,
        long numberOfGroupSessions,
        long numberOfUniqueParticipants,
        long totalParticipantSessionAssociations,
        BigDecimal averageSessionParticipationsPerBeneficiary) {
}
