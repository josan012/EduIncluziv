package md.eduincluziv.regulation.infrastructure;

import java.util.Set;
import md.eduincluziv.document.infrastructure.StoredArtifactKeyProvider;
import md.eduincluziv.regulation.repository.RegulationRepository;
import org.springframework.stereotype.Component;

@Component
public final class RegulationArtifactKeyProvider implements StoredArtifactKeyProvider {
    private final RegulationRepository regulations;
    public RegulationArtifactKeyProvider(RegulationRepository regulations) { this.regulations = regulations; }
    @Override public Set<String> referencedStorageKeys() { return regulations.findAllStorageKeys(); }
}
