package md.eduincluziv.document.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LocalFileStorageAdapterTest {
    @TempDir Path temporaryDirectory;

    @Test
    void storesReadsListsAndDeletesOpaqueKeys() throws Exception {
        LocalFileStorageAdapter storage = new LocalFileStorageAdapter(temporaryDirectory.toString());
        String key = UUID.randomUUID().toString();
        byte[] bytes = "private bytes".getBytes(StandardCharsets.UTF_8);

        storage.store(key, new ByteArrayInputStream(bytes));

        assertThat(storage.exists(key)).isTrue();
        assertThat(storage.listKeys()).containsExactly(key);
        try (var input = storage.read(key)) {
            assertThat(input.readAllBytes()).containsExactly(bytes);
        }
        storage.delete(key);
        assertThat(storage.exists(key)).isFalse();
    }

    @Test
    void refusesTraversalAndNonUuidStorageKeys() {
        LocalFileStorageAdapter storage = new LocalFileStorageAdapter(temporaryDirectory.toString());
        assertThatThrownBy(() -> storage.read("../../etc/passwd")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void reconcilesStalePartialUploadFiles() throws Exception {
        LocalFileStorageAdapter storage = new LocalFileStorageAdapter(temporaryDirectory.toString());
        Path stale = temporaryDirectory.resolve(".upload-abandoned.part");
        java.nio.file.Files.writeString(stale, "partial");
        java.nio.file.Files.setLastModifiedTime(stale,
                java.nio.file.attribute.FileTime.from(java.time.Instant.parse("2020-01-01T00:00:00Z")));

        assertThat(storage.cleanupStaleUploads(java.time.Instant.parse("2021-01-01T00:00:00Z"))).isEqualTo(1);
        assertThat(java.nio.file.Files.exists(stale)).isFalse();
    }

    @Test
    void checksOrphanAgeBeforeReconciliation() throws Exception {
        LocalFileStorageAdapter storage = new LocalFileStorageAdapter(temporaryDirectory.toString());
        String key = UUID.randomUUID().toString();
        storage.store(key, new ByteArrayInputStream("private bytes".getBytes(StandardCharsets.UTF_8)));

        assertThat(storage.isOlderThan(key, Instant.now().plusSeconds(1))).isTrue();
        assertThat(storage.isOlderThan(key, Instant.now().minusSeconds(1))).isFalse();
    }
}
