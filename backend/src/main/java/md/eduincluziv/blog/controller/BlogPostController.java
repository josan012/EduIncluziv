package md.eduincluziv.blog.controller;

import java.time.Instant;
import java.util.UUID;
import jakarta.validation.Valid;
import md.eduincluziv.blog.domain.BlogPostStatus;
import md.eduincluziv.blog.dto.BlogAttachmentResponse;
import md.eduincluziv.blog.dto.BlogPostResponse;
import md.eduincluziv.blog.dto.SaveBlogPostRequest;
import md.eduincluziv.blog.service.BlogAttachmentService;
import md.eduincluziv.blog.service.BlogPostService;
import md.eduincluziv.security.AuthenticatedUser;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/blog-posts")
public class BlogPostController {
    private final BlogPostService service;
    private final BlogAttachmentService attachments;

    public BlogPostController(BlogPostService service, BlogAttachmentService attachments) {
        this.service = service;
        this.attachments = attachments;
    }

    @PostMapping
    public BlogPostResponse create(
            @AuthenticationPrincipal AuthenticatedUser actor,
            @Valid @RequestBody SaveBlogPostRequest request) {
        return service.create(actor, request);
    }

    @GetMapping
    public Page<BlogPostResponse> list(
            @AuthenticationPrincipal AuthenticatedUser actor,
            @RequestParam(required = false) BlogPostStatus status,
            @RequestParam(required = false) UUID authorId,
            @RequestParam(required = false) Instant publishedFrom,
            @RequestParam(required = false) Instant publishedTo,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "25") int size) {
        return service.list(actor, status, authorId, publishedFrom, publishedTo, page, size);
    }

    @GetMapping("/{id}")
    public BlogPostResponse get(@AuthenticationPrincipal AuthenticatedUser actor, @PathVariable UUID id) {
        return service.get(actor, id);
    }

    @PutMapping("/{id}")
    public BlogPostResponse update(
            @AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable UUID id,
            @Valid @RequestBody SaveBlogPostRequest request) {
        return service.update(actor, id, request);
    }

    @PostMapping("/{id}/publish")
    public BlogPostResponse publish(@AuthenticationPrincipal AuthenticatedUser actor, @PathVariable UUID id) {
        return service.publish(actor, id);
    }

    @PostMapping("/{id}/archive")
    public void archive(@AuthenticationPrincipal AuthenticatedUser actor, @PathVariable UUID id) {
        service.archive(actor, id);
    }

    @PostMapping(value = "/{id}/attachments", consumes = "multipart/form-data")
    public BlogAttachmentResponse upload(
            @AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable UUID id,
            @RequestPart("file") MultipartFile file) {
        return attachments.upload(actor, id, file);
    }

    @GetMapping("/{id}/attachments")
    public Page<BlogAttachmentResponse> attachments(
            @AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable UUID id,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "25") int size) {
        return attachments.list(actor, id, page, size);
    }

    @DeleteMapping("/{id}/attachments/{attachmentId}")
    public ResponseEntity<Void> deleteAttachment(
            @AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable UUID id,
            @PathVariable UUID attachmentId) {
        attachments.delete(actor, id, attachmentId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{id}/attachments/{attachmentId}/content")
    public ResponseEntity<byte[]> download(
            @AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable UUID id,
            @PathVariable UUID attachmentId) {
        return attachments.download(actor, id, attachmentId);
    }
}
