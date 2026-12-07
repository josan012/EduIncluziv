package md.eduincluziv.document.infrastructure;

import java.util.Set;
import md.eduincluziv.document.repository.DocumentRepository;
import org.springframework.stereotype.Component;

@Component
public final class DocumentArtifactKeyProvider implements StoredArtifactKeyProvider {
    private final DocumentRepository documents;
    public DocumentArtifactKeyProvider(DocumentRepository documents) { this.documents = documents; }
    @Override public Set<String> referencedStorageKeys() { return documents.findAllStorageKeyBy(); }
}
