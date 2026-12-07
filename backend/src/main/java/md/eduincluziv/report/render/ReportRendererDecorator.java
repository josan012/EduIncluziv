package md.eduincluziv.report.render;

import java.io.IOException;
import md.eduincluziv.report.domain.ReportData;

public abstract class ReportRendererDecorator implements ReportRenderer {
    protected final ReportRenderer delegate;
    protected ReportRendererDecorator(ReportRenderer delegate) { this.delegate = delegate; }
    @Override public final byte[] render(ReportData data) throws IOException { return decorate(delegate.render(data)); }
    protected abstract byte[] decorate(byte[] pdf) throws IOException;
}
