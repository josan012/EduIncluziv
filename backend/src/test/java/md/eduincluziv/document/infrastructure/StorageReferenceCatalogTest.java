package md.eduincluziv.document.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class StorageReferenceCatalogTest {
    @Test void catalogRetainsReferencesOwnedByEveryPrivateArtifactModule() {
        StoredArtifactKeyProvider documents = () -> Set.of("doc-key");
        StoredArtifactKeyProvider reports = () -> Set.of("report-key");
        assertThat(new StorageReferenceCatalog(List.of(documents, reports)).allReferencedKeys())
                .containsExactlyInAnyOrder("doc-key", "report-key");
    }
}
