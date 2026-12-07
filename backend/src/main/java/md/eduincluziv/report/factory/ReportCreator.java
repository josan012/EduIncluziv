package md.eduincluziv.report.factory;

import md.eduincluziv.report.domain.ReportType;
import md.eduincluziv.report.generator.AbstractReportGenerator;

public abstract class ReportCreator {
    public abstract ReportType reportType();
    protected abstract AbstractReportGenerator createGenerator(ReportModuleBundle modules);
    public final AbstractReportGenerator create(ReportModuleBundle modules) {
        if (modules.reportType() != reportType()) throw new IllegalArgumentException("Creator and module family do not match.");
        return createGenerator(modules);
    }
}
