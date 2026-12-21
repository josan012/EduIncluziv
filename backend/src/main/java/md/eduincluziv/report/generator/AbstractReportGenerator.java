package md.eduincluziv.report.generator;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import md.eduincluziv.report.domain.ReportData;
import md.eduincluziv.report.domain.ReportDataBuilder;
import md.eduincluziv.report.domain.ReportDataContext;
import md.eduincluziv.report.domain.ReportInterval;
import md.eduincluziv.report.domain.ReportPeriod;
import md.eduincluziv.report.domain.ReportSection;
import md.eduincluziv.report.domain.ReportStatistics;
import md.eduincluziv.report.domain.ReportStudentIdentity;
import md.eduincluziv.report.factory.ReportModuleBundle;
import md.eduincluziv.user.api.Role;

public abstract class AbstractReportGenerator {
    private final ReportModuleBundle modules;
    protected AbstractReportGenerator(ReportModuleBundle modules) { this.modules = modules; }

    /** Fixed workflow: validate → authorize → collect → calculate → build. */
    public final ReportData generate(ReportDataContext context) {
        validate(context);
        modules.policy().authorize(context.actor(), context.currentRole(), context.type());
        var statistics = modules.statistics().calculate(context.actor().id(), context.studentId(), context.interval());
        ReportDataBuilder builder = new ReportDataBuilder().title(modules.policy().title())
                .type(context.type()).period(context.period()).interval(context.interval())
                .studentId(context.studentId()).statistics(statistics);
        for (ReportSection section : modules.sections().sections(context, statistics)) builder.addSection(section);
        appendRoleSpecificSection(builder, context);
        return builder.build();
    }

    /** Fixed aggregate workflow: validate scope → authorize role → calculate → build. */
    public final ReportData generateAggregate(md.eduincluziv.common.security.ActorIdentity actor, Role currentRole,
                                              ReportPeriod period, ReportInterval interval,
                                              List<ReportStudentIdentity> students,
                                              boolean allActiveStudents) {
        if (actor == null || period == null || interval == null || students == null || students.isEmpty()
                || students.stream().anyMatch(student -> student == null || student.id() == null)
                || new HashSet<>(students.stream().map(ReportStudentIdentity::id).toList()).size() != students.size()) {
            throw new IllegalArgumentException("Aggregate report scope is incomplete or invalid.");
        }
        var type = modules.reportType();
        modules.policy().authorize(actor, currentRole, type);
        List<UUID> studentIds = students.stream().map(ReportStudentIdentity::id).toList();
        Map<UUID, ReportStatistics> statisticsByStudent =
                modules.statistics().calculateForStudents(actor, studentIds, interval);
        List<ReportStatistics> values = students.stream().map(student -> {
            ReportStatistics result = statisticsByStudent.get(student.id());
            if (result == null) throw new IllegalStateException("Aggregate statistics are incomplete.");
            return result;
        }).toList();
        ReportStatistics totals = values.stream().reduce(new ReportStatistics(0, 0),
                (total, item) -> new ReportStatistics(total.assessmentCount() + item.assessmentCount(),
                        total.professionalSessionCount() + item.professionalSessionCount()));
        ReportDataContext context = new ReportDataContext(actor, currentRole, null, type, period, interval);
        ReportDataBuilder builder = new ReportDataBuilder()
                .title(modules.policy().title() + (allActiveStudents ? " — all active students" : " — selected students"))
                .type(type).period(period).interval(interval).statistics(totals);
        List<List<String>> studentRows = students.stream().map(student -> {
            ReportStatistics statistics = statisticsByStudent.get(student.id());
            return List.of(student.lastName() + " " + student.firstName(), student.id().toString(),
                    student.registrationCode(), Long.toString(statistics.assessmentCount()),
                    Long.toString(statistics.professionalSessionCount()));
        }).toList();
        builder.addSection(ReportSection.table("Students included",
                List.of("Student", "ID", "Registration code", "Assessments", "Sessions"), studentRows));
        builder.addSection(ReportSection.table("Aggregate activity totals", List.of("Metric", "Total"), List.of(
                List.of("Students included", Integer.toString(students.size())),
                List.of("Assessments in period", Long.toString(totals.assessmentCount())),
                List.of("Professional sessions in period", Long.toString(totals.professionalSessionCount())))));
        builder.addSection(new ReportSection("Scope", List.of(
                "This report contains student identifiers and activity counts only. It excludes clinical narratives, observations, diagnoses, and assessment results.")));
        appendRoleSpecificSection(builder, context);
        return builder.build();
    }

    protected abstract void appendRoleSpecificSection(ReportDataBuilder builder, ReportDataContext context);

    private void validate(ReportDataContext context) {
        if (context == null || context.actor() == null || context.studentId() == null || context.type() != modules.reportType()
                || context.interval() == null || context.period() == null)
            throw new IllegalArgumentException("Report request is incomplete or mismatched.");
    }
}
