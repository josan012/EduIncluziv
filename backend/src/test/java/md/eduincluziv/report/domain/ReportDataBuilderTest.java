package md.eduincluziv.report.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ReportDataBuilderTest {
    @Test void validatesRequiredFieldsAndCopiesSectionCollection() {
        assertThatThrownBy(() -> new ReportDataBuilder().build()).isInstanceOf(IllegalArgumentException.class);
        var sections = new ArrayList<ReportSection>();
        var builder = new ReportDataBuilder().title("Summary").type(ReportType.PSYCHOLOGICAL)
                .period(ReportPeriod.MONTHLY)
                .interval(new ReportInterval(LocalDate.of(2024, 2, 1), LocalDate.of(2024, 2, 29), "2023-2024"))
                .studentId(UUID.randomUUID()).statistics(new ReportStatistics(2, 3));
        sections.add(new ReportSection("Activity", java.util.List.of("line")));
        sections.forEach(builder::addSection);
        ReportData result = builder.build(); sections.clear();
        assertThat(result.sections()).hasSize(1);
        assertThatThrownBy(() -> result.sections().clear()).isInstanceOf(UnsupportedOperationException.class);
    }
}
