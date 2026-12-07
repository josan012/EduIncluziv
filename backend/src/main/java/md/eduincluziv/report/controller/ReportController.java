package md.eduincluziv.report.controller;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import jakarta.validation.Valid;
import md.eduincluziv.report.domain.ReportPeriod;
import md.eduincluziv.report.domain.ReportType;
import md.eduincluziv.report.dto.CreateReportRequest;
import md.eduincluziv.report.dto.ReportMetadataResponse;
import md.eduincluziv.report.dto.ReportStudentOptionResponse;
import md.eduincluziv.report.service.ReportService;
import md.eduincluziv.security.AuthenticatedUser;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.data.domain.Page;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/reports")
public class ReportController {
    private final ReportService reports;
    public ReportController(ReportService reports) { this.reports = reports; }

    @PostMapping
    public ResponseEntity<ReportMetadataResponse> create(@AuthenticationPrincipal AuthenticatedUser actor,
                                                          @Valid @RequestBody CreateReportRequest request) {
        var response = reports.create(actor, request);
        return ResponseEntity.created(URI.create("/api/v1/reports/" + response.id())).body(response);
    }

    @GetMapping("/students")
    public org.springframework.data.domain.Page<ReportStudentOptionResponse> students(
            @AuthenticationPrincipal AuthenticatedUser actor,
            @RequestParam(required = false) String query,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        return reports.findStudentOptions(actor, query, page, size);
    }

    @GetMapping
    public Page<ReportMetadataResponse> list(@AuthenticationPrincipal AuthenticatedUser actor,
            @RequestParam(required = false) UUID studentId, @RequestParam(required = false) ReportType type,
            @RequestParam(required = false) ReportPeriod period, @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "25") int size) {
        return reports.list(actor, studentId, type, period, page, size);
    }

    @GetMapping("/{reportId}")
    public ReportMetadataResponse get(@AuthenticationPrincipal AuthenticatedUser actor,
                                      @PathVariable UUID reportId) { return reports.get(actor, reportId); }

    @GetMapping("/{reportId}/file")
    public ResponseEntity<ByteArrayResource> download(@AuthenticationPrincipal AuthenticatedUser actor,
                                                       @PathVariable UUID reportId) {
        var artifact = reports.download(actor, reportId);
        byte[] bytes = artifact.content();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .header(HttpHeaders.PRAGMA, "no-cache")
                .header("X-Content-Type-Options", "nosniff")
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(artifact.filename(), StandardCharsets.UTF_8).build().toString())
                .contentType(MediaType.parseMediaType(artifact.mediaType())).contentLength(bytes.length)
                .body(new ByteArrayResource(bytes));
    }

    @PostMapping("/{reportId}/archive")
    public ResponseEntity<Void> archive(@AuthenticationPrincipal AuthenticatedUser actor,
                                        @PathVariable UUID reportId) {
        reports.archive(actor, reportId);
        return ResponseEntity.noContent().build();
    }
}
