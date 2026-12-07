package md.eduincluziv.report.render;

import java.io.IOException;

public final class HeaderDecorator extends ReportRendererDecorator {
    public HeaderDecorator(ReportRenderer delegate) { super(delegate); }
    @Override protected byte[] decorate(byte[] pdf) throws IOException {
        return PdfDecorationSupport.add(pdf, new PdfDecorationSupport.Position(8, 50, 28, false), "EduIncluziv");
    }
}
