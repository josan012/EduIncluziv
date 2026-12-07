package md.eduincluziv.student.controller;

import java.net.URI;
import java.util.List;
import java.util.UUID;
import jakarta.validation.Valid;
import md.eduincluziv.security.AuthenticatedUser;
import md.eduincluziv.student.domain.StudentStatus;
import md.eduincluziv.student.dto.CreateStudentRequest;
import md.eduincluziv.student.dto.StudentAssignmentRequest;
import md.eduincluziv.student.dto.StudentAssignmentResponse;
import md.eduincluziv.student.dto.StudentResponse;
import md.eduincluziv.student.dto.UpdateStudentRequest;
import md.eduincluziv.student.service.StudentService;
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
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/students")
public class StudentController {

    private final StudentService students;

    public StudentController(StudentService students) {
        this.students = students;
    }

    @GetMapping
    public Page<StudentResponse> list(
            @AuthenticationPrincipal AuthenticatedUser actor,
            @RequestParam(required = false) String query,
            @RequestParam(required = false) StudentStatus status,
            @RequestParam(required = false) UUID classId,
            @RequestParam(defaultValue = "false") boolean assignedOnly,
            @RequestParam(defaultValue = "false") boolean includeArchived,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "25") int size) {
        return students.findAssigned(actor, query, status, classId, assignedOnly, includeArchived, page, size);
    }

    @PostMapping
    public ResponseEntity<StudentResponse> create(@AuthenticationPrincipal AuthenticatedUser actor,
                                                   @Valid @RequestBody CreateStudentRequest request) {
        StudentResponse created = students.create(actor, request);
        return ResponseEntity.created(URI.create("/api/v1/students/" + created.id())).body(created);
    }

    @GetMapping("/{studentId}")
    public StudentResponse get(@AuthenticationPrincipal AuthenticatedUser actor, @PathVariable UUID studentId) {
        return students.findById(actor, studentId);
    }

    @PutMapping("/{studentId}")
    public StudentResponse replace(@AuthenticationPrincipal AuthenticatedUser actor,
                                   @PathVariable UUID studentId,
                                   @Valid @RequestBody UpdateStudentRequest request) {
        return students.update(actor, studentId, request);
    }

    @PostMapping("/{studentId}/archive")
    public StudentResponse archive(@AuthenticationPrincipal AuthenticatedUser actor,
                                   @PathVariable UUID studentId) {
        return students.archive(actor, studentId);
    }

    @GetMapping("/{studentId}/assignments")
    public List<StudentAssignmentResponse> assignmentHistory(@AuthenticationPrincipal AuthenticatedUser actor,
                                                              @PathVariable UUID studentId) {
        return students.assignmentHistory(actor, studentId);
    }

    @PostMapping("/{studentId}/assignments")
    public ResponseEntity<StudentAssignmentResponse> assign(@AuthenticationPrincipal AuthenticatedUser actor,
                                                             @PathVariable UUID studentId,
                                                             @Valid @RequestBody StudentAssignmentRequest request) {
        StudentAssignmentResponse result = students.assignSpecialist(actor, studentId, request);
        return ResponseEntity.created(URI.create("/api/v1/students/" + studentId + "/assignments/" + result.id()))
                .body(result);
    }

    @DeleteMapping("/{studentId}/assignments/{assignmentId}")
    public ResponseEntity<Void> revokeAssignment(@AuthenticationPrincipal AuthenticatedUser actor,
                                                 @PathVariable UUID studentId,
                                                 @PathVariable UUID assignmentId) {
        students.revokeAssignment(actor, studentId, assignmentId);
        return ResponseEntity.noContent().build();
    }
}
