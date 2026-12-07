package md.eduincluziv.report.generator;

import md.eduincluziv.report.domain.ReportDataBuilder;
import md.eduincluziv.report.domain.ReportDataContext;
import md.eduincluziv.report.domain.ReportSection;
import md.eduincluziv.report.factory.ReportModuleBundle;

public final class PsychopedagogicalReportGenerator extends AbstractReportGenerator {
    public PsychopedagogicalReportGenerator(ReportModuleBundle modules) { super(modules); }
    @Override protected void appendRoleSpecificSection(ReportDataBuilder builder, ReportDataContext context) {
        builder.addSection(new ReportSection("Scope", java.util.List.of("Psychopedagogical activity totals only; no assessment findings are included.")));
    }
}
