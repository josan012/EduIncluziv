package md.eduincluziv.session.repository;

public record SessionStatisticsAggregate(
        Long numberOfSessions,
        Long numberOfIndividualSessions,
        Long numberOfGroupSessions,
        Long numberOfUniqueParticipants,
        Long totalParticipantSessionAssociations) {
}
