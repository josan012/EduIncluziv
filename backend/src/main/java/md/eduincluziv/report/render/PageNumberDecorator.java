package md.eduincluziv.report.render;

import java.io.IOException;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;

public final class PageNumberDecorator extends ReportRendererDecorator {
    public PageNumberDecorator(ReportRenderer delegate) { super(delegate); }
    @Override protected byte[] decorate(byte[] pdf) throws IOException {
        try (PDDocument document = Loader.loadPDF(pdf);
             java.io.ByteArrayOutputStream output = new java.io.ByteArrayOutputStream();
             java.io.InputStream fontStream = getClass().getResourceAsStream("/fonts/DejaVuSans.ttf")) {
            if (fontStream == null) throw new IOException("The configured Unicode font is unavailable.");
            var font = org.apache.pdfbox.pdmodel.font.PDType0Font.load(document, fontStream);
            int count = document.getNumberOfPages();
            for (int index = 0; index < count; index++) {
                var page = document.getPage(index);
                try (var content = new org.apache.pdfbox.pdmodel.PDPageContentStream(document, page,
                        org.apache.pdfbox.pdmodel.PDPageContentStream.AppendMode.APPEND, true, true)) {
                    content.beginText(); content.setFont(font, 7);
                    content.newLineAtOffset(page.getMediaBox().getWidth() - 90, 28);
                    content.showText("Page " + (index + 1) + " of " + count); content.endText();
                }
            }
            document.save(output); return output.toByteArray();
        }
    }
}
