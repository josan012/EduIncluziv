package md.eduincluziv.report.factory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import md.eduincluziv.common.security.ActorIdentity;
import md.eduincluziv.assessment.api.AssessmentReportStatisticsQuery;
import md.eduincluziv.report.domain.ReportDataContext;
import md.eduincluziv.report.domain.ReportInterval;
import md.eduincluziv.report.domain.ReportPeriod;
import md.eduincluziv.report.domain.ReportSection;
import md.eduincluziv.report.domain.ReportStatistics;
import md.eduincluziv.report.domain.ReportType;
import md.eduincluziv.report.generator.PsychologicalReportGenerator;
import md.eduincluziv.security.AuthenticatedUser;
import md.eduincluziv.session.api.SessionReportStatisticsQuery;
import md.eduincluziv.user.api.Role;
import org.junit.jupiter.api.Test;

class ReportPatternTest {
    @Test void factoryMethodSelectsTheReportGeneratorSubclass() {
        var creator = new PsychologicalReportCreator();
        var modules = new PsychologistModuleFactory(mock(AssessmentReportStatisticsQuery.class),
                mock(SessionReportStatisticsQuery.class)).createFamily();
        assertThat(creator.create(modules)).isInstanceOf(PsychologicalReportGenerator.class);
        assertThatThrownBy(() -> creator.create(new SupportTeacherModuleFactory(mock(AssessmentReportStatisticsQuery.class),
                mock(SessionReportStatisticsQuery.class)).createFamily())).isInstanceOf(IllegalArgumentException.class);
    }
    @Test void abstractFactoryProductsAreACompatibleRoleFamily() {
        var factory = new PsychopedagogueModuleFactory(mock(AssessmentReportStatisticsQuery.class),
                mock(SessionReportStatisticsQuery.class));
        var family = factory.createFamily();
        assertThat(family.reportType()).isEqualTo(ReportType.PSYCHOPEDAGOGICAL);
        assertThat(family.statistics().reportType()).isEqualTo(family.reportType());
        assertThat(family.sections().reportType()).isEqualTo(family.reportType());
        assertThat(family.policy().reportType()).isEqualTo(family.reportType());
        assertThatThrownBy(() -> family.policy().authorize(new AuthenticatedUser(UUID.randomUUID(), "x@y.z", "X", "x",
                Role.PSYCHOLOGIST), Role.PSYCHOLOGIST, ReportType.PSYCHOPEDAGOGICAL)).isInstanceOf(RuntimeException.class);
    }
    @Test void templateRunsPolicyBeforeAggregationAndBuildsImmutableResult() {
        var order = new java.util.ArrayList<String>();
        UUID id = UUID.randomUUID();
        ReportStatisticsProvider stats = new ReportStatisticsProvider() {
            public ReportType reportType() { return ReportType.PSYCHOLOGICAL; }
            public ReportStatistics calculate(UUID caller, UUID student, ReportInterval interval) {
                order.add("statistics"); return new ReportStatistics(1, 2);
            }
            public java.util.Map<UUID, ReportStatistics> calculateForStudents(ActorIdentity actor, List<UUID> students,
                    ReportInterval interval) { return java.util.Map.of(); }
        };
        ReportSectionProvider sections = new ReportSectionProvider() {
            public ReportType reportType() { return ReportType.PSYCHOLOGICAL; }
            public List<ReportSection> sections(ReportDataContext context, ReportStatistics statistics) {
                order.add("sections"); return List.of(new ReportSection("Count", List.of("1")));
            }
        };
        ReportIdentityPolicy policy = new ReportIdentityPolicy() {
            public ReportType reportType() { return ReportType.PSYCHOLOGICAL; }
            public String title() { return "Psychological activity summary"; }
            public void authorize(ActorIdentity actor, Role currentRole, ReportType type) { order.add("authorize"); }
        };
        var family = new ReportModuleBundle(ReportType.PSYCHOLOGICAL, stats, sections, policy);
        var actor = new AuthenticatedUser(id, "psych@example.org", "Psych", "hash", Role.PSYCHOLOGIST);
        var result = new PsychologicalReportGenerator(family).generate(new ReportDataContext(actor, Role.PSYCHOLOGIST, UUID.randomUUID(),
                ReportType.PSYCHOLOGICAL, ReportPeriod.WEEKLY,
                new ReportInterval(LocalDate.of(2024, 1, 1), LocalDate.of(2024, 1, 7), "2023-2024")));
        assertThat(order).containsExactly("authorize", "statistics", "sections");
        assertThat(result.statistics().professionalSessionCount()).isEqualTo(2);
        assertThat(result.sections()).hasSize(2);
    }
}
