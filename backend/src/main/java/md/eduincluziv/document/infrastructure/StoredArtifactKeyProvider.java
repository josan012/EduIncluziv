package md.eduincluziv.document.infrastructure;

import java.util.Set;

public interface StoredArtifactKeyProvider {
    Set<String> referencedStorageKeys();
}
