package md.eduincluziv.report.factory;

import md.eduincluziv.report.domain.ReportType;
import md.eduincluziv.report.generator.AbstractReportGenerator;
import md.eduincluziv.report.generator.PsychologicalReportGenerator;
import org.springframework.stereotype.Component;

@Component
public final class PsychologicalReportCreator extends ReportCreator {
    @Override public ReportType reportType() { return ReportType.PSYCHOLOGICAL; }
    @Override protected AbstractReportGenerator createGenerator(ReportModuleBundle modules) { return new PsychologicalReportGenerator(modules); }
}
