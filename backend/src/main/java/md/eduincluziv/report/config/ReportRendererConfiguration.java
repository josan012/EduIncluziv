package md.eduincluziv.report.config;

import md.eduincluziv.report.render.BasicPdfReportRenderer;
import md.eduincluziv.report.render.FooterDecorator;
import md.eduincluziv.report.render.HeaderDecorator;
import md.eduincluziv.report.render.PageNumberDecorator;
import md.eduincluziv.report.render.PdfRenderer;
import md.eduincluziv.report.render.ReportRenderer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class ReportRendererConfiguration {
    @Bean
    ReportRenderer reportRenderer(PdfRenderer pdfRenderer) {
        BasicPdfReportRenderer basic = new BasicPdfReportRenderer(pdfRenderer);
        return new PageNumberDecorator(new FooterDecorator(new HeaderDecorator(basic)));
    }
}
