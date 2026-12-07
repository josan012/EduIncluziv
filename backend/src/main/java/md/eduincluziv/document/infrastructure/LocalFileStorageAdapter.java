package md.eduincluziv.document.infrastructure;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.FileTime;
import java.nio.file.attribute.PosixFilePermission;
import java.time.Instant;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public final class LocalFileStorageAdapter implements DocumentStorage {
    private final Path root;

    public LocalFileStorageAdapter(@Value("${app.documents.storage-path:./var/private-documents}") String root) {
        this.root = Path.of(root).toAbsolutePath().normalize();
    }

    @Override
    public void store(String storageKey, InputStream content) throws IOException {
        Path destination = resolve(storageKey);
        ensurePrivateRoot();
        Path temporary = Files.createTempFile(root, ".upload-", ".part");
        try {
            setPermissionsIfSupported(temporary, Set.of(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE));
            try (var output = Files.newOutputStream(temporary, StandardOpenOption.WRITE)) {
                content.transferTo(output);
            }
            try {
                Files.move(temporary, destination, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException exception) {
                Files.move(temporary, destination);
            }
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    @Override
    public InputStream read(String storageKey) throws IOException {
        return Files.newInputStream(resolve(storageKey), StandardOpenOption.READ,
                java.nio.file.LinkOption.NOFOLLOW_LINKS);
    }

    @Override
    public void delete(String storageKey) throws IOException {
        Files.deleteIfExists(resolve(storageKey));
    }

    @Override
    public boolean exists(String storageKey) {
        try {
            return Files.isRegularFile(resolve(storageKey), java.nio.file.LinkOption.NOFOLLOW_LINKS);
        } catch (IllegalArgumentException exception) {
            return false;
        }
    }

    @Override
    public boolean isOlderThan(String storageKey, Instant cutoff) throws IOException {
        Path path = resolve(storageKey);
        if (!Files.isRegularFile(path, java.nio.file.LinkOption.NOFOLLOW_LINKS)) return false;
        return Files.getLastModifiedTime(path, java.nio.file.LinkOption.NOFOLLOW_LINKS)
                .toInstant().isBefore(cutoff);
    }

    @Override
    public Set<String> listKeys() throws IOException {
        Set<String> keys = new HashSet<>();
        if (!Files.exists(root)) return Set.of();
        try (DirectoryStream<Path> files = Files.newDirectoryStream(root)) {
            for (Path file : files) {
                if (Files.isRegularFile(file, java.nio.file.LinkOption.NOFOLLOW_LINKS)
                        && file.getFileName().toString().matches("[0-9a-fA-F-]{36}")) {
                    keys.add(file.getFileName().toString());
                }
            }
        }
        return Set.copyOf(keys);
    }

    @Override
    public int cleanupStaleUploads(Instant olderThan) throws IOException {
        if (!Files.exists(root)) return 0;
        int removed = 0;
        try (DirectoryStream<Path> files = Files.newDirectoryStream(root, ".upload-*.part")) {
            for (Path file : files) {
                FileTime modified = Files.getLastModifiedTime(file, java.nio.file.LinkOption.NOFOLLOW_LINKS);
                if (modified.toInstant().isBefore(olderThan)
                        && Files.isRegularFile(file, java.nio.file.LinkOption.NOFOLLOW_LINKS)) {
                    Files.delete(file);
                    removed++;
                }
            }
        }
        return removed;
    }

    private Path resolve(String storageKey) {
        if (storageKey == null || !isUuid(storageKey)) {
            throw new IllegalArgumentException("Invalid internal storage key.");
        }
        Path path = root.resolve(storageKey).normalize();
        if (!path.startsWith(root) || path.equals(root)) {
            throw new IllegalArgumentException("Invalid internal storage key.");
        }
        return path;
    }

    private void ensurePrivateRoot() throws IOException {
        Files.createDirectories(root);
        setPermissionsIfSupported(root, Set.of(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE,
                PosixFilePermission.OWNER_EXECUTE));
    }

    private void setPermissionsIfSupported(Path path, Set<PosixFilePermission> permissions) throws IOException {
        try {
            Files.setPosixFilePermissions(path, permissions);
        } catch (UnsupportedOperationException exception) {
            // The containing storage volume's ACL is authoritative on non-POSIX filesystems.
        }
    }

    private boolean isUuid(String value) {
        try {
            UUID.fromString(value);
            return true;
        } catch (IllegalArgumentException exception) {
            return false;
        }
    }
}
