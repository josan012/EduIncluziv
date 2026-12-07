package md.eduincluziv.report.factory;

import md.eduincluziv.report.domain.ReportType;
import md.eduincluziv.report.generator.AbstractReportGenerator;
import md.eduincluziv.report.generator.PsychopedagogicalReportGenerator;
import org.springframework.stereotype.Component;

@Component
public final class PsychopedagogicalReportCreator extends ReportCreator {
    @Override public ReportType reportType() { return ReportType.PSYCHOPEDAGOGICAL; }
    @Override protected AbstractReportGenerator createGenerator(ReportModuleBundle modules) { return new PsychopedagogicalReportGenerator(modules); }
}
