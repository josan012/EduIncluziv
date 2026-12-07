package md.eduincluziv.dossier.controller;

import java.util.UUID;
import md.eduincluziv.security.AuthenticatedUser;
import md.eduincluziv.dossier.dto.StudentDossierResponse;
import md.eduincluziv.dossier.facade.StudentDossierFacade;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/students/{studentId}/dossier")
public class StudentDossierController {
    private final StudentDossierFacade dossier;
    public StudentDossierController(StudentDossierFacade dossier) { this.dossier = dossier; }

    @GetMapping
    public ResponseEntity<StudentDossierResponse> get(@AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable UUID studentId, @RequestParam(defaultValue = "0") int page) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(dossier.get(actor, studentId, page));
    }
}
