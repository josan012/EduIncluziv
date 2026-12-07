package md.eduincluziv.report.generator;

import md.eduincluziv.report.domain.ReportDataBuilder;
import md.eduincluziv.report.domain.ReportDataContext;
import md.eduincluziv.report.domain.ReportSection;
import md.eduincluziv.report.factory.ReportModuleBundle;

public final class InstitutionalReportGenerator extends AbstractReportGenerator {
    public InstitutionalReportGenerator(ReportModuleBundle modules) { super(modules); }
    @Override protected void appendRoleSpecificSection(ReportDataBuilder builder, ReportDataContext context) {
        builder.addSection(new ReportSection("Scope", java.util.List.of("Institution-wide disclosure is disabled pending an approved aggregation policy.")));
    }
}
