package md.eduincluziv.assessment.service;

import java.time.Clock;
import java.time.LocalDate;
import java.util.UUID;
import md.eduincluziv.assessment.domain.AssessmentType;
import md.eduincluziv.assessment.dto.AssessmentResponse;
import md.eduincluziv.assessment.dto.CreateAssessmentRequest;
import md.eduincluziv.assessment.dto.UpdateAssessmentRequest;
import md.eduincluziv.assessment.entity.Assessment;
import md.eduincluziv.assessment.mapper.AssessmentMapper;
import md.eduincluziv.assessment.repository.AssessmentRepository;
import md.eduincluziv.assessment.validator.AssessmentValidator;
import md.eduincluziv.common.audit.AuditRecorder;
import md.eduincluziv.common.exception.ApiException;
import md.eduincluziv.security.AuthenticatedUser;
import md.eduincluziv.student.entity.Student;
import md.eduincluziv.student.repository.StudentRepository;
import md.eduincluziv.student.service.StudentAccessPolicy;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AssessmentService {

    private final AssessmentRepository assessments;
    private final StudentRepository students;
    private final StudentAccessPolicy accessPolicy;
    private final AssessmentValidator validator;
    private final AssessmentMapper mapper;
    private final AuditRecorder audit;
    private final Clock clock;

    public AssessmentService(AssessmentRepository assessments, StudentRepository students,
                             StudentAccessPolicy accessPolicy, AssessmentValidator validator, AssessmentMapper mapper,
                             AuditRecorder audit, Clock clock) {
        this.assessments = assessments;
        this.students = students;
        this.accessPolicy = accessPolicy;
        this.validator = validator;
        this.mapper = mapper;
        this.audit = audit;
        this.clock = clock;
    }

    @Transactional
    public AssessmentResponse create(AuthenticatedUser actor, CreateAssessmentRequest request) {
        accessPolicy.requireStudentAssignment(actor, request.studentId());
        Student student = students.findByIdAndArchivedAtIsNull(request.studentId()).orElseThrow(this::studentNotFound);
        Assessment previous = findPrevious(request.previousAssessmentId(), student.getId());
        validator.validate(request.assessmentType(), request.assessmentDate(), request.nextAssessmentDate(), previous);
        Assessment assessment = assessments.saveAndFlush(new Assessment(student, actor.id(), request.assessmentType(),
                request.assessmentDate(), request.results(), optionalText(request.professionalObservations()),
                optionalText(request.recommendations()), previous, request.nextAssessmentDate(), clock.instant()));
        audit.record(actor.id(), "ASSESSMENT_CREATED", "ASSESSMENT", assessment.getId(), "SUCCEEDED");
        return mapper.toResponse(assessment);
    }

    @Transactional(readOnly = true)
    public AssessmentResponse get(AuthenticatedUser actor, UUID assessmentId) {
        accessPolicy.requireProfessional(actor);
        Assessment assessment = assessments.findById(assessmentId).orElseThrow(this::assessmentNotFound);
        accessPolicy.requireStudentAssignment(actor, assessment.getStudent().getId());
        return mapper.toResponse(assessment);
    }

    @Transactional
    public AssessmentResponse update(AuthenticatedUser actor, UUID assessmentId, UpdateAssessmentRequest request) {
        accessPolicy.requireProfessional(actor);
        Assessment current = assessments.findById(assessmentId).orElseThrow(this::assessmentNotFound);
        accessPolicy.requireStudentAssignment(actor, current.getStudent().getId());
        requireOwner(actor, current);
        if (current.getArchivedAt() != null) {
            throw archivedAssessment();
        }
        Assessment assessment = assessments.findForUpdateByIdAndResponsibleSpecialistId(assessmentId, actor.id())
                .orElseThrow(this::assessmentNotFound);
        requireExpectedVersion(request.version(), assessment.getVersion());
        Assessment previous = findPrevious(request.previousAssessmentId(), assessment.getStudent().getId());
        validator.validate(request.assessmentType(), request.assessmentDate(), request.nextAssessmentDate(), previous);
        assessment.updateContent(request.assessmentType(), request.assessmentDate(), request.results(),
                optionalText(request.professionalObservations()), optionalText(request.recommendations()),
                previous, request.nextAssessmentDate(), clock.instant());
        assessments.flush();
        audit.record(actor.id(), "ASSESSMENT_UPDATED", "ASSESSMENT", assessmentId, "SUCCEEDED");
        return mapper.toResponse(assessment);
    }

    @Transactional(readOnly = true)
    public Page<AssessmentResponse> findHistory(AuthenticatedUser actor, UUID studentId, AssessmentType type,
                                                 LocalDate fromDate, LocalDate toDate, boolean includeArchived,
                                                 int page, int size) {
        accessPolicy.requireProfessional(actor);
        validateFilters(fromDate, toDate, page, size);
        if (studentId != null) {
            accessPolicy.requireStudentAssignment(actor, studentId);
        }
        return assessments.findAuthorizedHistory(actor.id(), studentId, type, fromDate, toDate, includeArchived,
                        PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "assessmentDate")
                                .and(Sort.by(Sort.Direction.DESC, "createdAt"))))
                .map(mapper::toResponse);
    }

    @Transactional
    public void archive(AuthenticatedUser actor, UUID assessmentId) {
        accessPolicy.requireProfessional(actor);
        Assessment assessment = assessments.findById(assessmentId).orElseThrow(this::assessmentNotFound);
        accessPolicy.requireStudentAssignment(actor, assessment.getStudent().getId());
        requireOwner(actor, assessment);
        if (assessment.getArchivedAt() != null) {
            throw archivedAssessment();
        }
        assessment.archive(actor.id(), clock.instant());
        audit.record(actor.id(), "ASSESSMENT_ARCHIVED", "ASSESSMENT", assessmentId, "SUCCEEDED");
    }

    private Assessment findPrevious(UUID previousId, UUID studentId) {
        if (previousId == null) {
            return null;
        }
        Assessment previous = assessments.findById(previousId).orElseThrow(() ->
                new ApiException(HttpStatus.BAD_REQUEST, "INVALID_ASSESSMENT_REFERENCE",
                        "The referenced assessment is not available."));
        if (!previous.getStudent().getId().equals(studentId)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_ASSESSMENT_REFERENCE",
                    "The referenced assessment is not available.");
        }
        return previous;
    }

    private void validateFilters(LocalDate fromDate, LocalDate toDate, int page, int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_PAGE", "Pagination values are invalid.");
        }
        if (fromDate != null && toDate != null && fromDate.isAfter(toDate)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_DATE_RANGE", "The date range is invalid.");
        }
    }

    private void requireOwner(AuthenticatedUser actor, Assessment assessment) {
        if (!assessment.getResponsibleSpecialistId().equals(actor.id())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "ASSESSMENT_MODIFICATION_FORBIDDEN",
                    "Only the responsible specialist may modify this assessment.");
        }
    }

    private String optionalText(String value) {
        return value == null ? "" : value;
    }

    private ApiException studentNotFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "STUDENT_NOT_FOUND", "The requested student was not found.");
    }

    private ApiException assessmentNotFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "ASSESSMENT_NOT_FOUND", "The requested assessment was not found.");
    }

    private ApiException archivedAssessment() {
        return new ApiException(HttpStatus.CONFLICT, "ASSESSMENT_ARCHIVED", "Archived assessments cannot be changed.");
    }

    private void requireExpectedVersion(Long expectedVersion, long currentVersion) {
        if (expectedVersion == null || expectedVersion != currentVersion) {
            throw new ApiException(HttpStatus.CONFLICT, "CONCURRENT_UPDATE",
                    "The assessment changed after it was loaded. Reload and retry.");
        }
    }

}
