package md.eduincluziv.report.factory;

import java.util.Set;
import md.eduincluziv.document.infrastructure.StoredArtifactKeyProvider;
import md.eduincluziv.report.repository.ReportRepository;
import org.springframework.stereotype.Component;

@Component
public final class ReportArtifactKeyProvider implements StoredArtifactKeyProvider {
    private final ReportRepository reports;
    public ReportArtifactKeyProvider(ReportRepository reports) { this.reports = reports; }
    @Override public Set<String> referencedStorageKeys() { return reports.findAllArtifactStorageKeyBy(); }
}
