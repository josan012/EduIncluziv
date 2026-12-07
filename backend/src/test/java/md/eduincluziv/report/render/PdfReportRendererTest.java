package md.eduincluziv.report.render;

import static org.assertj.core.api.Assertions.assertThat;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;
import md.eduincluziv.report.domain.ReportData;
import md.eduincluziv.report.domain.ReportDataBuilder;
import md.eduincluziv.report.domain.ReportInterval;
import md.eduincluziv.report.domain.ReportPeriod;
import md.eduincluziv.report.domain.ReportSection;
import md.eduincluziv.report.domain.ReportStatistics;
import md.eduincluziv.report.domain.ReportType;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;

class PdfReportRendererTest {
    @Test void aggregatePdfIncludesStudentNamesAndIdsWithoutSingleStudentReference() throws Exception {
        UUID studentId = UUID.randomUUID();
        ReportData data = new ReportData("Raport agregat", ReportType.PSYCHOLOGICAL,
                ReportPeriod.MONTHLY, LocalDate.of(2024, 2, 1), LocalDate.of(2024, 2, 29), "2023-2024",
                null, List.of(ReportSection.table("Elevi incluși",
                        List.of("Elev", "ID", "evaluations", "sessions"),
                        List.of(List.of("Popescu Ana", studentId.toString(), "2", "3")))),
                new ReportStatistics(2, 3));
        byte[] bytes = new PdfBoxRendererAdapter().render(data);

        try (var document = Loader.loadPDF(bytes)) {
            String text = new PDFTextStripper().getText(document).replaceAll("\\s+", "");
            assertThat(text).contains("Elev", "ID", "evaluations", "sessions", "PopescuAna",
                    studentId.toString(), "2", "3")
                    .doesNotContain("Studentreference:null");
        }
    }

    @Test void tablesRepeatTheirHeaderAfterPageBreaksAndRetainEveryRow() throws Exception {
        List<List<String>> rows = IntStream.range(1, 81)
                .mapToObj(index -> List.of("Student " + index, "ID-" + index, "CES"))
                .toList();
        ReportData data = new ReportData("Aggregate report", ReportType.PSYCHOLOGICAL,
                ReportPeriod.ANNUAL, LocalDate.of(2023, 9, 1), LocalDate.of(2024, 8, 31), "2023-2024",
                null, List.of(ReportSection.table("Students", List.of("Name", "ID", "Status"), rows)),
                new ReportStatistics(0, 0));

        byte[] bytes = new PdfBoxRendererAdapter().render(data);

        try (var document = Loader.loadPDF(bytes)) {
            assertThat(document.getNumberOfPages()).isGreaterThan(1);
            String text = new PDFTextStripper().getText(document);
            assertThat(text).contains("Name", "ID", "Status", "Student 1", "Student 80");
            assertThat(text.split("Name", -1)).hasSize(document.getNumberOfPages() + 1);
        }
    }

    @Test void adapterProducesParsableUnicodePdfAndDecoratorsComposeWithoutInvalidatingIt() throws Exception {
        ReportData data = new ReportDataBuilder().title("Raport educațional").type(ReportType.PSYCHOLOGICAL)
                .period(ReportPeriod.MONTHLY)
                .interval(new ReportInterval(LocalDate.of(2024, 2, 1), LocalDate.of(2024, 2, 29), "2023-2024"))
                .studentId(UUID.randomUUID()).statistics(new ReportStatistics(2, 3))
                .addSection(new ReportSection("Activitate", List.of("Ședință și evaluare — învățare",
                        "Assessments recorded in period: 2",
                        "Professional sessions involving the student: 3"))).build();
        ReportRenderer renderer = new PageNumberDecorator(
                new FooterDecorator(new HeaderDecorator(new BasicPdfReportRenderer(new PdfBoxRendererAdapter()))));

        byte[] bytes = renderer.render(data);
        try (var document = Loader.loadPDF(bytes)) {
            assertThat(document.getNumberOfPages()).isPositive();
            String text = new PDFTextStripper().getText(document).replaceAll("\\s+", "");
            assertThat(text).contains("Raporteducațional", "Ședințășievaluare",
                    "Assessmentsrecordedinperiod:2", "Professionalsessionsinvolvingthestudent:3",
                    "EduIncluziv", "GeneratedbyEduIncluziv", "Page1of");
            assertThat(text).doesNotContain("CONFIDENTIAL", "confidential", "notanofficial", "DRAFT");
        }
    }

    @Test void longReportWrapsAndPaginatesContentWithDecorationsOnEveryPage() throws Exception {
        List<String> content = IntStream.range(1, 181)
                .mapToObj(index -> "Evidence " + index + " — Ședință și evaluare pentru obiectivul educațional.")
                .toList();
        ReportData data = new ReportDataBuilder().title("Raport educațional extins")
                .type(ReportType.PSYCHOLOGICAL).period(ReportPeriod.ANNUAL)
                .interval(new ReportInterval(LocalDate.of(2023, 9, 1), LocalDate.of(2024, 8, 31), "2023-2024"))
                .studentId(UUID.randomUUID()).statistics(new ReportStatistics(0, 0))
                .addSection(new ReportSection("Observații și dovezi", content)).build();
        ReportRenderer renderer = new PageNumberDecorator(
                new FooterDecorator(new HeaderDecorator(new BasicPdfReportRenderer(new PdfBoxRendererAdapter()))));

        byte[] bytes = renderer.render(data);
        try (var document = Loader.loadPDF(bytes)) {
            int pageCount = document.getNumberOfPages();
            assertThat(pageCount).isGreaterThan(1);
            for (int index = 0; index < pageCount; index++) {
                var stripper = new PDFTextStripper();
                stripper.setStartPage(index + 1);
                stripper.setEndPage(index + 1);
                String text = stripper.getText(document).replaceAll("\\s+", "");
                assertThat(text).contains("EduIncluziv", "GeneratedbyEduIncluziv",
                        "Page" + (index + 1) + "of" + pageCount)
                        .doesNotContain("CONFIDENTIAL", "confidential", "notanofficial", "DRAFT");
            }
            String allText = new PDFTextStripper().getText(document).replaceAll("\\s+", " ");
            assertThat(allText).contains("Evidence 1", "Evidence 180", "Ședință și evaluare");
        }
    }
}
