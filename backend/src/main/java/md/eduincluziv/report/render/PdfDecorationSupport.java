package md.eduincluziv.report.render;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType0Font;

final class PdfDecorationSupport {
    private PdfDecorationSupport() { }
    static byte[] add(byte[] source, Position position, String text) throws IOException {
        try (PDDocument document = org.apache.pdfbox.Loader.loadPDF(source);
             ByteArrayOutputStream output = new ByteArrayOutputStream();
             InputStream fontStream = PdfDecorationSupport.class.getResourceAsStream("/fonts/DejaVuSans.ttf")) {
            if (fontStream == null) throw new IOException("The configured Unicode font is unavailable.");
            PDType0Font font = PDType0Font.load(document, fontStream);
            for (var page : document.getPages()) {
                try (PDPageContentStream content = new PDPageContentStream(document, page,
                        PDPageContentStream.AppendMode.APPEND, true, true)) {
                    content.beginText(); content.setFont(font, position.size);
                    content.newLineAtOffset(position.x(page.getMediaBox().getWidth()),
                            position.y(page.getMediaBox().getHeight()));
                    content.showText(text); content.endText();
                }
            }
            document.save(output); return output.toByteArray();
        }
    }
    static byte[] watermark(byte[] source, String text) throws IOException {
        try (PDDocument document = org.apache.pdfbox.Loader.loadPDF(source);
             ByteArrayOutputStream output = new ByteArrayOutputStream();
             InputStream fontStream = PdfDecorationSupport.class.getResourceAsStream("/fonts/DejaVuSans.ttf")) {
            if (fontStream == null) throw new IOException("The configured Unicode font is unavailable.");
            PDType0Font font = PDType0Font.load(document, fontStream);
            var state = new org.apache.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState();
            state.setNonStrokingAlphaConstant(0.14f);
            for (var page : document.getPages()) {
                float width = page.getMediaBox().getWidth();
                float height = page.getMediaBox().getHeight();
                try (PDPageContentStream content = new PDPageContentStream(document, page,
                        PDPageContentStream.AppendMode.PREPEND, true, true)) {
                    content.setGraphicsStateParameters(state);
                    content.setNonStrokingColor(0.45f);
                    content.transform(org.apache.pdfbox.util.Matrix.getRotateInstance(Math.toRadians(32), width / 2, height / 2));
                    content.beginText(); content.setFont(font, 24);
                    content.newLineAtOffset(45, 0); content.showText(text); content.endText();
                }
            }
            document.save(output); return output.toByteArray();
        }
    }
    record Position(float size, float x, float top, boolean bottom) {
        float x(float width) { return x < 0 ? width + x : x; }
        float y(float height) { return bottom ? 28 : height - top; }
    }
}
