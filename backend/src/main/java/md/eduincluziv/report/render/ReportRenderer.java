package md.eduincluziv.report.render;

import java.io.IOException;
import md.eduincluziv.report.domain.ReportData;

public interface ReportRenderer { byte[] render(ReportData data) throws IOException; }
