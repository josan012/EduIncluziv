package md.eduincluziv.report.factory;

import md.eduincluziv.report.domain.ReportType;
import md.eduincluziv.report.generator.AbstractReportGenerator;
import md.eduincluziv.report.generator.InstitutionalReportGenerator;
import org.springframework.stereotype.Component;

@Component
public final class InstitutionalReportCreator extends ReportCreator {
    @Override public ReportType reportType() { return ReportType.INSTITUTIONAL; }
    @Override protected AbstractReportGenerator createGenerator(ReportModuleBundle modules) { return new InstitutionalReportGenerator(modules); }
}
