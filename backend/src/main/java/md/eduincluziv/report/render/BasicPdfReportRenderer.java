package md.eduincluziv.report.render;

import java.io.IOException;
import md.eduincluziv.report.domain.ReportData;

public final class BasicPdfReportRenderer implements ReportRenderer {
    private final PdfRenderer pdfRenderer;
    public BasicPdfReportRenderer(PdfRenderer pdfRenderer) { this.pdfRenderer = pdfRenderer; }
    @Override public byte[] render(ReportData data) throws IOException { return pdfRenderer.render(data); }
}
