package md.eduincluziv.session.controller;

import java.util.UUID;
import md.eduincluziv.security.AuthenticatedUser;
import md.eduincluziv.session.dto.ProfessionalSessionResponse;
import md.eduincluziv.session.service.ProfessionalSessionService;
import org.springframework.data.domain.Page;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/students/{studentId}/sessions")
public class StudentSessionController {

    private final ProfessionalSessionService sessions;

    public StudentSessionController(ProfessionalSessionService sessions) {
        this.sessions = sessions;
    }

    @GetMapping
    public Page<ProfessionalSessionResponse> list(@AuthenticationPrincipal AuthenticatedUser actor,
                                                   @PathVariable UUID studentId,
                                                   @RequestParam(defaultValue = "0") int page,
                                                   @RequestParam(defaultValue = "25") int size) {
        return sessions.findStudentHistory(actor, studentId, page, size);
    }
}
