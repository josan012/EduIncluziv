package md.eduincluziv.document.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.UUID;
import md.eduincluziv.document.entity.DocumentRecord;
import org.junit.jupiter.api.Test;

class DocumentLifecycleTest {
    @Test
    void newlyCreatedContentRemainsQuarantinedAndUnscanned() {
        DocumentRecord document = new DocumentRecord(UUID.randomUUID().toString(), "record.pdf", "application/pdf",
                100, DocumentCategory.STUDENT_RECORD, UUID.randomUUID(), UUID.randomUUID(), "0".repeat(64),
                Instant.parse("2026-01-01T00:00:00Z"));

        assertThat(document.getStatus()).isEqualTo(DocumentStatus.QUARANTINED);
        assertThat(document.getScanStatus()).isEqualTo(DocumentScanStatus.NOT_SCANNED);
        document.markStorageMissing();
        assertThat(document.getStatus()).isEqualTo(DocumentStatus.STORAGE_MISSING);
        assertThat(document.getScanStatus()).isEqualTo(DocumentScanStatus.NOT_SCANNED);
    }

    @Test
    void quarantinedDocumentCanBeArchivedWithoutDeletingItsMetadata() {
        DocumentRecord document = new DocumentRecord(UUID.randomUUID().toString(), "record.pdf", "application/pdf",
                100, DocumentCategory.STUDENT_RECORD, UUID.randomUUID(), UUID.randomUUID(), "0".repeat(64),
                Instant.parse("2026-01-01T00:00:00Z"));

        document.archive(Instant.parse("2026-01-02T00:00:00Z"));
        assertThat(document.getStatus()).isEqualTo(DocumentStatus.ARCHIVED);
        assertThat(document.getArchivedAt()).isEqualTo(Instant.parse("2026-01-02T00:00:00Z"));
    }
}
