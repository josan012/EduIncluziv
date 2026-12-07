package md.eduincluziv.student.controller;

import java.net.URI;
import java.util.UUID;
import jakarta.validation.Valid;
import md.eduincluziv.security.AuthenticatedUser;
import md.eduincluziv.student.dto.SchoolClassRequest;
import md.eduincluziv.student.dto.SchoolClassResponse;
import md.eduincluziv.student.service.SchoolClassService;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/classes")
public class SchoolClassController {

    private final SchoolClassService classes;

    public SchoolClassController(SchoolClassService classes) {
        this.classes = classes;
    }

    @GetMapping
    public Page<SchoolClassResponse> list(@AuthenticationPrincipal AuthenticatedUser actor,
                                          @RequestParam(required = false) String academicYear,
                                          @RequestParam(defaultValue = "0") int page,
                                          @RequestParam(defaultValue = "100") int size) {
        return classes.findActive(actor, academicYear, page, size);
    }

    @PostMapping
    public ResponseEntity<SchoolClassResponse> create(@AuthenticationPrincipal AuthenticatedUser actor,
                                                       @Valid @RequestBody SchoolClassRequest request) {
        SchoolClassResponse created = classes.create(actor, request);
        return ResponseEntity.created(URI.create("/api/v1/classes/" + created.id())).body(created);
    }

    @PatchMapping("/{classId}")
    public SchoolClassResponse update(@AuthenticationPrincipal AuthenticatedUser actor,
                                      @PathVariable UUID classId,
                                      @Valid @RequestBody SchoolClassRequest request) {
        return classes.update(actor, classId, request);
    }

    @PostMapping("/{classId}/archive")
    public ResponseEntity<Void> archive(@AuthenticationPrincipal AuthenticatedUser actor,
                                        @PathVariable UUID classId) {
        classes.archive(actor, classId);
        return ResponseEntity.noContent().build();
    }
}
