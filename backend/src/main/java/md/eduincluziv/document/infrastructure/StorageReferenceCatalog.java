package md.eduincluziv.document.infrastructure;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Component;

@Component
public final class StorageReferenceCatalog {
    private final List<StoredArtifactKeyProvider> providers;
    public StorageReferenceCatalog(List<StoredArtifactKeyProvider> providers) { this.providers = List.copyOf(providers); }
    public Set<String> allReferencedKeys() {
        Set<String> keys = new HashSet<>();
        providers.forEach(provider -> keys.addAll(provider.referencedStorageKeys()));
        return Set.copyOf(keys);
    }
}
