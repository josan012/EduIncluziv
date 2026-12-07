package md.eduincluziv.document.infrastructure;

import java.io.IOException;
import java.io.InputStream;
import java.time.Instant;
import java.util.Set;

public interface DocumentStorage {
    void store(String storageKey, InputStream content) throws IOException;
    InputStream read(String storageKey) throws IOException;
    void delete(String storageKey) throws IOException;
    boolean exists(String storageKey);
    boolean isOlderThan(String storageKey, Instant cutoff) throws IOException;
    Set<String> listKeys() throws IOException;
    int cleanupStaleUploads(Instant olderThan) throws IOException;
}
