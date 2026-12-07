package md.eduincluziv.report.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Future;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.Test;

class ReportOutputCatalogTest {
    @Test
    void enumSingletonIsTheSameInstanceAcrossConcurrentAccess() throws Exception {
        try (var executor = Executors.newFixedThreadPool(8)) {
            List<Future<ReportOutputCatalog>> results = new ArrayList<>();
            for (int index = 0; index < 64; index++) {
                results.add(executor.submit(() -> ReportOutputCatalog.INSTANCE));
            }
            for (Future<ReportOutputCatalog> result : results) {
                assertThat(result.get()).isSameAs(ReportOutputCatalog.INSTANCE);
            }
        }
    }

    @Test
    void catalogProvidesOnlyImmutableFormatMetadataUsedByReportDownloads() {
        var output = ReportOutputCatalog.INSTANCE.formatFor(ReportType.PSYCHOLOGICAL);
        assertThat(output.extension()).isEqualTo("pdf");
        assertThat(output.mediaType()).isEqualTo("application/pdf");
        assertThat(ReportOutputCatalog.INSTANCE.formatFor(ReportType.INSTITUTIONAL)).isEqualTo(output);
    }
}
