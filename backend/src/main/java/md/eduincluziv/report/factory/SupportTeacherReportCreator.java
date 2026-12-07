package md.eduincluziv.report.factory;

import md.eduincluziv.report.domain.ReportType;
import md.eduincluziv.report.generator.AbstractReportGenerator;
import md.eduincluziv.report.generator.SupportTeacherReportGenerator;
import org.springframework.stereotype.Component;

@Component
public final class SupportTeacherReportCreator extends ReportCreator {
    @Override public ReportType reportType() { return ReportType.SUPPORT_TEACHER; }
    @Override protected AbstractReportGenerator createGenerator(ReportModuleBundle modules) { return new SupportTeacherReportGenerator(modules); }
}
