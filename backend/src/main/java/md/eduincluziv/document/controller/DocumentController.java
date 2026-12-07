package md.eduincluziv.document.controller;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import jakarta.validation.constraints.NotNull;
import md.eduincluziv.document.domain.DocumentCategory;
import md.eduincluziv.document.dto.DocumentDownload;
import md.eduincluziv.document.dto.DocumentMetadataResponse;
import md.eduincluziv.document.dto.DocumentReconciliationResponse;
import md.eduincluziv.document.service.DocumentReconciliationService;
import md.eduincluziv.document.service.DocumentService;
import md.eduincluziv.security.AuthenticatedUser;
import md.eduincluziv.student.service.StudentAccessPolicy;
import org.springframework.core.io.InputStreamResource;
import org.springframework.data.domain.Page;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@Validated
@RestController
@RequestMapping("/api/v1/documents")
public class DocumentController {
    private final DocumentService documents;
    private final DocumentReconciliationService reconciliation;
    private final StudentAccessPolicy accessPolicy;

    public DocumentController(DocumentService documents, DocumentReconciliationService reconciliation,
                              StudentAccessPolicy accessPolicy) {
        this.documents = documents;
        this.reconciliation = reconciliation;
        this.accessPolicy = accessPolicy;
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<DocumentMetadataResponse> upload(@AuthenticationPrincipal AuthenticatedUser actor,
            @RequestParam @NotNull UUID studentId, @RequestParam @NotNull DocumentCategory category,
            @RequestParam("file") @NotNull MultipartFile file) {
        DocumentMetadataResponse created = documents.upload(actor, studentId, category, file);
        return ResponseEntity.created(URI.create("/api/v1/documents/" + created.id() + "/metadata"))
                .body(created);
    }

    @GetMapping("/{documentId}/metadata")
    public DocumentMetadataResponse metadata(@AuthenticationPrincipal AuthenticatedUser actor,
                                             @PathVariable UUID documentId) {
        return documents.metadata(actor, documentId);
    }

    @GetMapping("/{documentId}/content")
    public ResponseEntity<InputStreamResource> download(@AuthenticationPrincipal AuthenticatedUser actor,
                                                        @PathVariable UUID documentId) throws IOException {
        DocumentDownload download = documents.download(actor, documentId);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .header(HttpHeaders.PRAGMA, "no-cache")
                .header("X-Content-Type-Options", "nosniff")
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(download.filename(), StandardCharsets.UTF_8).build().toString())
                .contentType(MediaType.parseMediaType(download.mediaType()))
                .contentLength(download.fileSize())
                .body(new InputStreamResource(download.content()));
    }

    @PostMapping("/{documentId}/archive")
    public ResponseEntity<Void> archive(@AuthenticationPrincipal AuthenticatedUser actor,
                                        @PathVariable UUID documentId) {
        documents.archive(actor, documentId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{documentId}/manual-release")
    public DocumentMetadataResponse manuallyRelease(@AuthenticationPrincipal AuthenticatedUser actor,
                                                     @PathVariable UUID documentId) {
        return documents.manuallyRelease(actor, documentId);
    }

    @PostMapping("/reconciliation")
    public DocumentReconciliationResponse reconcile(@AuthenticationPrincipal AuthenticatedUser actor) {
        accessPolicy.requireAdministrator(actor);
        return reconciliation.reconcile(actor);
    }

    @GetMapping("/students/{studentId}")
    public Page<DocumentMetadataResponse> listForStudent(@AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable UUID studentId, @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "25") int size) {
        return documents.listForStudent(actor, studentId, page, size);
    }
}
