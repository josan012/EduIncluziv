package md.eduincluziv.report.service;

import org.apache.pdfbox.pdmodel.PDDocument;

public final class IllegalDirectPdfBoxFixture {
    private final PDDocument document;

    public IllegalDirectPdfBoxFixture(PDDocument document) {
        this.document = document;
    }

    public PDDocument document() {
        return document;
    }
}
