package md.eduincluziv.document.access;

import java.io.IOException;
import java.util.UUID;
import md.eduincluziv.document.dto.DocumentDownload;
import md.eduincluziv.document.dto.DocumentMetadataResponse;
import md.eduincluziv.document.entity.DocumentRecord;
import md.eduincluziv.security.AuthenticatedUser;
import md.eduincluziv.document.infrastructure.DocumentStorage;
import md.eduincluziv.document.repository.DocumentRepository;

/** Raw document subject. It is constructed only inside the protection proxy. */
final class DefaultDocumentAccess implements DocumentAccess {
    private final DocumentRepository documents;
    private final DocumentStorage storage;

    DefaultDocumentAccess(DocumentRepository documents, DocumentStorage storage) {
        this.documents = documents;
        this.storage = storage;
    }

    @Override
    public DocumentMetadataResponse metadata(AuthenticatedUser actor, UUID documentId) {
        return metadata(load(documentId));
    }

    private DocumentMetadataResponse metadata(DocumentRecord record) {
        return new DocumentMetadataResponse(record.getId(), record.getOriginalFilename(), record.getMediaType(),
                record.getFileSize(), record.getCategory(), record.getStudentId(), record.getUploadedByUserId(),
                record.getSha256(), record.getStatus(), record.getScanStatus(), record.getCreatedAt(), record.getArchivedAt());
    }

    @Override
    public DocumentDownload download(AuthenticatedUser actor, UUID documentId) throws IOException {
        DocumentRecord record = load(documentId);
        return new DocumentDownload(storage.read(record.getStorageKey()), record.getOriginalFilename(),
                record.getMediaType(), record.getFileSize());
    }

    @Override
    public void authorize(AuthenticatedUser actor, UUID documentId) {
        load(documentId);
    }

    private DocumentRecord load(UUID documentId) {
        return documents.findById(documentId).orElseThrow(() -> new IllegalArgumentException("document not found"));
    }
}
