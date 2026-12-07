package md.eduincluziv.report.render;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import md.eduincluziv.report.domain.ReportData;
import md.eduincluziv.report.domain.ReportSection;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import org.springframework.stereotype.Component;

@Component
public final class PdfBoxRendererAdapter implements PdfRenderer {
    private static final float LEFT = 50;
    private static final float RIGHT = 50;
    private static final float BOTTOM = 82;
    private static final float PAGE_TOP = 745;
    private static final float TABLE_FONT_SIZE = 8.5f;
    private static final float TABLE_LINE_HEIGHT = 11;
    private static final float CELL_PADDING_X = 5;
    private static final float CELL_PADDING_Y = 6;
    private static final Color TABLE_BLUE = new Color(39, 99, 222);
    private static final Color TABLE_STRIPE = new Color(244, 247, 251);
    private static final Color TABLE_GRID = new Color(217, 225, 235);
    private static final Color TEXT = new Color(35, 54, 80);

    @Override public byte[] render(ReportData data) throws IOException {
        try (PDDocument document = new PDDocument(); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            PDType0Font font;
            try (InputStream stream = getClass().getResourceAsStream("/fonts/DejaVuSans.ttf")) {
                if (stream == null) throw new IOException("The configured Unicode font is unavailable.");
                font = PDType0Font.load(document, stream);
            }
            PageWriter writer = new PageWriter(document, font);
            try {
                writer.writeLine(data.title(), 15);
                writer.writeLine("Type: " + data.type(), 10);
                writer.writeLine("Period: " + data.startDate() + " through " + data.endDate(), 10);
                writer.writeLine("Academic year: " + data.academicYear(), 10);
                if (data.studentId() != null) writer.writeLine("Student reference: " + data.studentId(), 10);
                writer.writeRule();
                for (ReportSection section : data.sections()) {
                    writer.writeLine(section.title(), 15);
                    if (section.isTable()) writer.writeTable(section.columns(), section.rows());
                    else for (String line : section.lines()) writer.writeLine(line, 10);
                    writer.addSpace(18);
                }
            } finally {
                writer.close();
            }
            document.save(output);
            return output.toByteArray();
        }
    }

    private static final class PageWriter implements AutoCloseable {
        private final PDDocument document;
        private final PDType0Font font;
        private PDPage page;
        private PDPageContentStream content;
        private float y;

        private PageWriter(PDDocument document, PDType0Font font) throws IOException {
            this.document = document;
            this.font = font;
            newPage();
        }

        private void writeLine(String value, float fontSize) throws IOException {
            float maxWidth = PDRectangle.A4.getWidth() - LEFT - RIGHT;
            List<String> wrapped = wrap(value, fontSize, maxWidth);
            float lineHeight = fontSize == 15 ? 26 : 17;
            for (String line : wrapped) {
                ensureSpace(lineHeight);
                content.beginText();
                content.setNonStrokingColor(TEXT);
                content.setFont(font, fontSize);
                content.newLineAtOffset(LEFT, y);
                content.showText(line);
                content.endText();
                y -= lineHeight;
            }
        }

        private void writeTable(List<String> columns, List<List<String>> rows) throws IOException {
            float tableWidth = PDRectangle.A4.getWidth() - LEFT - RIGHT;
            float[] widths = columnWidths(columns, rows, tableWidth - columns.size());
            drawTableHeader(columns, widths, tableWidth);
            for (int rowIndex = 0; rowIndex < rows.size(); rowIndex++) {
                List<String> row = rows.get(rowIndex);
                List<List<String>> cells = new ArrayList<>(columns.size());
                float rowHeight = 2 * CELL_PADDING_Y;
                for (int columnIndex = 0; columnIndex < columns.size(); columnIndex++) {
                    List<String> lines = wrap(row.get(columnIndex), TABLE_FONT_SIZE,
                            widths[columnIndex] - 2 * CELL_PADDING_X);
                    cells.add(lines);
                    rowHeight = Math.max(rowHeight, lines.size() * TABLE_LINE_HEIGHT + 2 * CELL_PADDING_Y);
                }
                if (y - rowHeight < BOTTOM) {
                    newPage();
                    drawTableHeader(columns, widths, tableWidth);
                }
                drawTableRow(cells, widths, tableWidth, rowHeight, rowIndex % 2 == 0);
            }
        }

        private void drawTableHeader(List<String> columns, float[] widths, float tableWidth) throws IOException {
            float height = 25;
            ensureSpace(height);
            content.setNonStrokingColor(TABLE_BLUE);
            content.addRect(LEFT, y - height, tableWidth, height);
            content.fill();
            content.setNonStrokingColor(Color.WHITE);
            content.setStrokingColor(Color.WHITE);
            float x = LEFT;
            for (int index = 0; index < columns.size(); index++) {
                content.beginText();
                content.setFont(font, TABLE_FONT_SIZE);
                content.newLineAtOffset(x + CELL_PADDING_X, y - 16);
                content.showText(firstLine(columns.get(index), widths[index] - 2 * CELL_PADDING_X));
                content.endText();
                x += widths[index] + 1;
            }
            y -= height;
        }

        private void drawTableRow(List<List<String>> cells, float[] widths, float tableWidth, float height,
                                  boolean striped) throws IOException {
            content.setNonStrokingColor(striped ? TABLE_STRIPE : Color.WHITE);
            content.addRect(LEFT, y - height, tableWidth, height);
            content.fill();
            content.setStrokingColor(TABLE_GRID);
            content.setLineWidth(0.45f);
            content.addRect(LEFT, y - height, tableWidth, height);
            float x = LEFT;
            for (int index = 0; index < widths.length; index++) {
                if (index > 0) {
                    content.moveTo(x, y);
                    content.lineTo(x, y - height);
                }
                float baseline = y - CELL_PADDING_Y - TABLE_LINE_HEIGHT + 2;
                content.setNonStrokingColor(TEXT);
                for (String line : cells.get(index)) {
                    content.beginText();
                    content.setFont(font, TABLE_FONT_SIZE);
                    content.newLineAtOffset(x + CELL_PADDING_X, baseline);
                    content.showText(line);
                    content.endText();
                    baseline -= TABLE_LINE_HEIGHT;
                }
                x += widths[index] + 1;
            }
            content.stroke();
            y -= height;
        }

        private float[] columnWidths(List<String> columns, List<List<String>> rows, float available) throws IOException {
            float[] weights = new float[columns.size()];
            float total = 0;
            for (int columnIndex = 0; columnIndex < columns.size(); columnIndex++) {
                float weight = width(columns.get(columnIndex), TABLE_FONT_SIZE);
                for (List<String> row : rows) {
                    weight = Math.max(weight, Math.min(190, width(row.get(columnIndex), TABLE_FONT_SIZE)));
                }
                weights[columnIndex] = Math.max(24, weight);
                total += weights[columnIndex];
            }
            float[] result = new float[columns.size()];
            for (int index = 0; index < result.length; index++) result[index] = available * weights[index] / total;
            return result;
        }

        private List<String> wrap(String value, float fontSize, float maxWidth) throws IOException {
            List<String> result = new ArrayList<>();
            StringBuilder current = new StringBuilder();
            String safe = safe(value);
            for (String word : safe.trim().split("\\s+")) {
                String candidate = current.isEmpty() ? word : current + " " + word;
                if (!current.isEmpty() && width(candidate, fontSize) > maxWidth) {
                    result.add(current.toString());
                    current.setLength(0);
                }
                if (width(word, fontSize) > maxWidth) {
                    if (!current.isEmpty()) {
                        result.add(current.toString());
                        current.setLength(0);
                    }
                    appendLongWord(result, word, fontSize, maxWidth);
                } else {
                    if (!current.isEmpty()) current.append(' ');
                    current.append(word);
                }
            }
            if (!current.isEmpty()) result.add(current.toString());
            return result.isEmpty() ? List.of("") : result;
        }

        private String firstLine(String value, float maxWidth) throws IOException {
            List<String> lines = wrap(value, TABLE_FONT_SIZE, maxWidth);
            return lines.getFirst();
        }

        private void appendLongWord(List<String> lines, String word, float fontSize, float maxWidth) throws IOException {
            StringBuilder current = new StringBuilder();
            for (int offset = 0; offset < word.length();) {
                int codePoint = word.codePointAt(offset);
                String glyph = new String(Character.toChars(codePoint));
                if (!current.isEmpty() && width(current + glyph, fontSize) > maxWidth) {
                    lines.add(current.toString());
                    current.setLength(0);
                }
                current.append(glyph);
                offset += Character.charCount(codePoint);
            }
            if (!current.isEmpty()) lines.add(current.toString());
        }

        private float width(String value, float fontSize) throws IOException {
            return font.getStringWidth(value) * fontSize / 1000;
        }

        private void ensureSpace(float height) throws IOException {
            if (y - height < BOTTOM) newPage();
        }

        private void addSpace(float height) throws IOException { ensureSpace(height); y -= height; }

        private void writeRule() throws IOException {
            addSpace(5);
            content.setStrokingColor(TABLE_BLUE);
            content.setLineWidth(2);
            content.moveTo(LEFT, y);
            content.lineTo(PDRectangle.A4.getWidth() - RIGHT, y);
            content.stroke();
            y -= 28;
        }

        private void newPage() throws IOException {
            if (content != null) content.close();
            page = new PDPage(PDRectangle.A4);
            document.addPage(page);
            content = new PDPageContentStream(document, page);
            y = PAGE_TOP;
        }

        private String safe(String value) { return value.replaceAll("[\\p{Cntrl}]", " "); }

        @Override public void close() throws IOException { if (content != null) content.close(); }
    }
}
