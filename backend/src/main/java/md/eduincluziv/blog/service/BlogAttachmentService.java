package md.eduincluziv.blog.service;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.util.EnumSet;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

import md.eduincluziv.audit.service.AuditService;
import md.eduincluziv.blog.domain.BlogPostStatus;
import md.eduincluziv.blog.dto.BlogAttachmentResponse;
import md.eduincluziv.blog.entity.BlogAttachment;
import md.eduincluziv.blog.entity.BlogPost;
import md.eduincluziv.blog.repository.BlogAttachmentRepository;
import md.eduincluziv.blog.repository.BlogPostRepository;
import md.eduincluziv.common.exception.ApiException;
import md.eduincluziv.document.infrastructure.DocumentStorage;
import md.eduincluziv.security.AuthenticatedUser;
import md.eduincluziv.user.domain.Role;
import md.eduincluziv.user.service.UserAccessService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

@Service
public class BlogAttachmentService {
    private static final Logger LOGGER = LoggerFactory.getLogger(BlogAttachmentService.class);
    private static final long MAX_FILE_SIZE = 5L * 1024 * 1024;
    private static final byte[] PNG_SIGNATURE = {
            (byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10
    };
    private static final byte[] PDF_SIGNATURE = {'%', 'P', 'D', 'F', '-'};

    private final BlogPostRepository posts;
    private final BlogAttachmentRepository attachments;
    private final UserAccessService access;
    private final DocumentStorage storage;
    private final Clock clock;
    private final AuditService audit;

    public BlogAttachmentService(
            BlogPostRepository posts,
            BlogAttachmentRepository attachments,
            UserAccessService access,
            DocumentStorage storage,
            Clock clock,
            AuditService audit) {
        this.posts = posts;
        this.attachments = attachments;
        this.access = access;
        this.storage = storage;
        this.clock = clock;
        this.audit = audit;
    }

    @Transactional
    public BlogAttachmentResponse upload(AuthenticatedUser actor, UUID postId, MultipartFile file) {
        Role role = active(actor);
        BlogPost post = posts.findById(postId).orElseThrow(this::missing);
        writeAccess(actor, role, post);

        byte[] content = readUpload(file);
        String mediaType = detectMediaType(content);
        String filename = validateFilename(file.getOriginalFilename(), mediaType);
        String storageKey = UUID.randomUUID().toString();
        try {
            storage.store(storageKey, new ByteArrayInputStream(content));
        } catch (IOException exception) {
            throw unavailable();
        }
        registerRollbackCleanup(storageKey);

        BlogAttachment attachment = attachments.save(new BlogAttachment(
                post,
                storageKey,
                filename,
                mediaType,
                content.length,
                sha256(content),
                clock.instant()));
        audit.record(actor.id(), "BLOG_ATTACHMENT_UPLOADED", "BLOG_ATTACHMENT", attachment.getId(), "SUCCEEDED");
        return response(attachment);
    }

    @Transactional(readOnly = true)
    public Page<BlogAttachmentResponse> list(AuthenticatedUser actor, UUID postId, int page, int size) {
        Role role = active(actor);
        if (page < 0 || size < 1 || size > 100) throw invalid();

        BlogPost post = posts.findById(postId).orElseThrow(this::missing);
        if (!visible(actor, role, post)) throw missing();
        return attachments.findAllByPostIdOrderByCreatedAtAscIdAsc(postId, PageRequest.of(page, size))
                .map(BlogAttachmentService::response);
    }

    @Transactional(readOnly = true)
    public ResponseEntity<byte[]> download(AuthenticatedUser actor, UUID postId, UUID attachmentId) {
        Role role = active(actor);
        BlogPost post = posts.findById(postId).orElseThrow(this::missing);
        if (!visible(actor, role, post)) throw missing();

        BlogAttachment attachment = attachments.findByIdAndPostId(attachmentId, postId)
                .orElseThrow(this::missing);
        audit.recordSensitiveAccess(actor.id(), "BLOG_ATTACHMENT_READ", "BLOG_ATTACHMENT", attachment.getId(), "SUCCEEDED");
        try (InputStream content = storage.read(attachment.getStorageKey())) {
            return ResponseEntity.ok()
                    .contentType(MediaType.parseMediaType(attachment.getMediaType()))
                    .header(HttpHeaders.CONTENT_DISPOSITION,
                            ContentDisposition.attachment().filename(attachment.getOriginalFilename()).build().toString())
                    .header(HttpHeaders.CACHE_CONTROL, "no-store")
                    .header("X-Content-Type-Options", "nosniff")
                    .body(content.readAllBytes());
        } catch (IOException exception) {
            throw unavailable();
        }
    }

    @Transactional
    public void delete(AuthenticatedUser actor, UUID postId, UUID attachmentId) {
        Role role = active(actor);
        BlogPost post = posts.findById(postId).orElseThrow(this::missing);
        writeAccess(actor, role, post);
        if (post.getStatus() == BlogPostStatus.ARCHIVED) throw conflict();

        BlogAttachment attachment = attachments.findByIdAndPostId(attachmentId, postId)
                .orElseThrow(this::missing);
        String storageKey = attachment.getStorageKey();
        UUID deletedId = attachment.getId();
        attachments.delete(attachment);
        audit.record(actor.id(), "BLOG_ATTACHMENT_DELETED", "BLOG_ATTACHMENT", deletedId, "SUCCEEDED");
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                try {
                    storage.delete(storageKey);
                } catch (IOException | RuntimeException failure) {
                    LOGGER.error("Blog attachment deletion cleanup failed; exceptionType={}",
                            failure.getClass().getName());
                }
            }
        });
    }

    private byte[] readUpload(MultipartFile file) {
        try {
            if (file == null || file.isEmpty() || file.getSize() > MAX_FILE_SIZE) throw invalid();
            byte[] content = file.getBytes();
            if (content.length > MAX_FILE_SIZE) throw invalid();
            return content;
        } catch (IOException exception) {
            throw invalid();
        }
    }

    private String detectMediaType(byte[] content) {
        if (startsWith(content, PNG_SIGNATURE)) return "image/png";
        if (content.length >= 3
                && (content[0] & 0xff) == 0xff
                && (content[1] & 0xff) == 0xd8
                && (content[2] & 0xff) == 0xff) {
            return "image/jpeg";
        }
        if (startsWith(content, PDF_SIGNATURE) && contains(content, "%%EOF")) return "application/pdf";
        throw invalid();
    }

    private String validateFilename(String filename, String mediaType) {
        if (filename == null
                || filename.isBlank()
                || filename.length() > 255
                || filename.contains("/")
                || filename.contains("\\")
                || filename.contains("..")) {
            throw invalid();
        }

        String lowerFilename = filename.toLowerCase(Locale.ROOT);
        boolean validExtension = switch (mediaType) {
            case "image/png" -> lowerFilename.endsWith(".png");
            case "image/jpeg" -> lowerFilename.endsWith(".jpg") || lowerFilename.endsWith(".jpeg");
            case "application/pdf" -> lowerFilename.endsWith(".pdf");
            default -> false;
        };
        if (!validExtension) throw invalid();
        return filename;
    }

    private boolean startsWith(byte[] content, byte[] signature) {
        if (content.length < signature.length) return false;
        for (int index = 0; index < signature.length; index++) {
            if (content[index] != signature[index]) return false;
        }
        return true;
    }

    private boolean contains(byte[] content, String marker) {
        byte[] expected = marker.getBytes(java.nio.charset.StandardCharsets.US_ASCII);
        outer: for (int start = 0; start <= content.length - expected.length; start++) {
            for (int offset = 0; offset < expected.length; offset++) {
                if (content[start + offset] != expected[offset]) continue outer;
            }
            return true;
        }
        return false;
    }

    private boolean visible(AuthenticatedUser actor, Role role, BlogPost post) {
        return role == Role.ADMIN
                || post.getAuthorUserId().equals(actor.id())
                || (post.getStatus() == BlogPostStatus.PUBLISHED
                        && (post.getVisibleRoles().isEmpty() || post.getVisibleRoles().contains(role)));
    }

    private void writeAccess(AuthenticatedUser actor, Role role, BlogPost post) {
        if (!Set.of(Role.ADMIN, Role.PSYCHOLOGIST, Role.PSYCHOPEDAGOGUE, Role.SUPPORT_TEACHER).contains(role)) {
            throw denied();
        }
        if (role != Role.ADMIN && !post.getAuthorUserId().equals(actor.id())) throw missing();
    }

    private Role active(AuthenticatedUser actor) {
        if (actor == null) throw denied();
        return access.requireActiveRole(actor.id(), Set.copyOf(EnumSet.allOf(Role.class)));
    }

    private void registerRollbackCleanup(String storageKey) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status != STATUS_COMMITTED) {
                    try {
                        storage.delete(storageKey);
                    } catch (IOException | RuntimeException failure) {
                        LOGGER.error("Blog attachment rollback cleanup failed; exceptionType={}",
                                failure.getClass().getName());
                    }
                }
            }
        });
    }

    private String sha256(byte[] content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private static BlogAttachmentResponse response(BlogAttachment attachment) {
        return new BlogAttachmentResponse(
                attachment.getId(),
                attachment.getOriginalFilename(),
                attachment.getMediaType(),
                attachment.getFileSize(),
                attachment.getCreatedAt());
    }

    private ApiException invalid() {
        return new ApiException(HttpStatus.BAD_REQUEST, "INVALID_BLOG_ATTACHMENT",
                "The attachment file is invalid.");
    }

    private ApiException denied() {
        return new ApiException(HttpStatus.FORBIDDEN, "ACCESS_DENIED",
                "You are not authorized to access this resource.");
    }

    private ApiException missing() {
        return new ApiException(HttpStatus.NOT_FOUND, "BLOG_POST_NOT_FOUND",
                "The post was not found.");
    }

    private ApiException unavailable() {
        return new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "BLOG_MEDIA_UNAVAILABLE",
                "Media is temporarily unavailable.");
    }

    private ApiException conflict() {
        return new ApiException(HttpStatus.CONFLICT, "BLOG_POST_STATE_CONFLICT",
                "The requested operation is not valid for the post's current state.");
    }
}
