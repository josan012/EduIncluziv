package md.eduincluziv.assessment.service;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import md.eduincluziv.assessment.domain.AssessmentType;
import md.eduincluziv.assessment.api.AssessmentReportStatisticsQuery;
import md.eduincluziv.assessment.dto.AssessmentResponse;
import md.eduincluziv.assessment.dto.CreateAssessmentRequest;
import md.eduincluziv.assessment.dto.UpdateAssessmentRequest;
import md.eduincluziv.assessment.entity.Assessment;
import md.eduincluziv.assessment.mapper.AssessmentMapper;
import md.eduincluziv.assessment.repository.AssessmentRepository;
import md.eduincluziv.assessment.repository.ReportAssessmentCount;
import md.eduincluziv.assessment.validator.AssessmentValidator;
import md.eduincluziv.common.audit.AuditRecorder;
import md.eduincluziv.common.exception.ApiException;
import md.eduincluziv.common.security.ActorIdentity;
import md.eduincluziv.student.api.StudentAccessQuery;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AssessmentService implements AssessmentReportStatisticsQuery {

    private final AssessmentRepository assessments;
    private final StudentAccessQuery students;
    private final AssessmentValidator validator;
    private final AssessmentMapper mapper;
    private final AuditRecorder audit;
    private final Clock clock;

    public AssessmentService(AssessmentRepository assessments, StudentAccessQuery students,
                             AssessmentValidator validator, AssessmentMapper mapper,
                             AuditRecorder audit, Clock clock) {
        this.assessments = assessments;
        this.students = students;
        this.validator = validator;
        this.mapper = mapper;
        this.audit = audit;
        this.clock = clock;
    }

    @Transactional
    public AssessmentResponse create(ActorIdentity actor, CreateAssessmentRequest request) {
        students.findActiveAssignedStudentForMutation(actor, request.studentId()).orElseThrow(this::studentNotFound);
        Assessment previous = findPrevious(request.previousAssessmentId(), request.studentId());
        validator.validate(request.assessmentType(), request.assessmentDate(), request.nextAssessmentDate(), previous);
        Assessment assessment = assessments.saveAndFlush(new Assessment(request.studentId(), actor.id(),
                request.assessmentType(), request.assessmentDate(), request.results(),
                optionalText(request.professionalObservations()), optionalText(request.recommendations()),
                previous, request.nextAssessmentDate(), clock.instant()));
        audit.record(actor.id(), "ASSESSMENT_CREATED", "ASSESSMENT", assessment.getId(), "SUCCEEDED");
        return mapper.toResponse(assessment);
    }

    @Transactional(readOnly = true)
    public AssessmentResponse get(ActorIdentity actor, UUID assessmentId) {
        students.requireProfessional(actor);
        Assessment assessment = assessments.findById(assessmentId).orElseThrow(this::assessmentNotFound);
        students.requireAssignedStudent(actor, assessment.getStudentId());
        return mapper.toResponse(assessment);
    }

    @Transactional
    public AssessmentResponse update(ActorIdentity actor, UUID assessmentId, UpdateAssessmentRequest request) {
        students.requireProfessional(actor);
        Assessment current = assessments.findById(assessmentId).orElseThrow(this::assessmentNotFound);
        students.requireAssignedStudentForMutation(actor, current.getStudentId());
        requireOwner(actor, current);
        if (current.getArchivedAt() != null) {
            throw archivedAssessment();
        }
        Assessment assessment = assessments.findForUpdateByIdAndResponsibleSpecialistId(assessmentId, actor.id())
                .orElseThrow(this::assessmentNotFound);
        requireExpectedVersion(request.version(), assessment.getVersion());
        Assessment previous = findPrevious(request.previousAssessmentId(), assessment.getStudentId());
        validator.validate(request.assessmentType(), request.assessmentDate(), request.nextAssessmentDate(), previous);
        assessment.updateContent(request.assessmentType(), request.assessmentDate(), request.results(),
                optionalText(request.professionalObservations()), optionalText(request.recommendations()),
                previous, request.nextAssessmentDate(), clock.instant());
        assessments.flush();
        audit.record(actor.id(), "ASSESSMENT_UPDATED", "ASSESSMENT", assessmentId, "SUCCEEDED");
        return mapper.toResponse(assessment);
    }

    @Transactional(readOnly = true)
    public Page<AssessmentResponse> findHistory(ActorIdentity actor, UUID studentId, AssessmentType type,
                                                 LocalDate fromDate, LocalDate toDate, boolean includeArchived,
                                                 int page, int size) {
        students.requireProfessional(actor);
        validateFilters(fromDate, toDate, page, size);
        if (studentId != null) {
            students.requireAssignedStudent(actor, studentId);
        }
        return findAuthorizedHistory(actor, studentId, type, fromDate, toDate, includeArchived, page, size)
                .map(mapper::toResponse);
    }

    @Transactional
    public void archive(ActorIdentity actor, UUID assessmentId) {
        students.requireProfessional(actor);
        Assessment assessment = assessments.findById(assessmentId).orElseThrow(this::assessmentNotFound);
        students.requireAssignedStudentForMutation(actor, assessment.getStudentId());
        requireOwner(actor, assessment);
        if (assessment.getArchivedAt() != null) {
            throw archivedAssessment();
        }
        assessment.archive(actor.id(), clock.instant());
        audit.record(actor.id(), "ASSESSMENT_ARCHIVED", "ASSESSMENT", assessmentId, "SUCCEEDED");
    }

    @Override
    @Transactional(readOnly = true)
    public long countReportableByStudentAndPeriod(ActorIdentity actor, UUID studentId,
                                                   LocalDate fromDate, LocalDate toDate) {
        students.requireAssignedStudent(actor, studentId);
        return assessments.countByStudentAndPeriod(studentId, fromDate, toDate);
    }

    @Override
    @Transactional(readOnly = true)
    public Map<UUID, Long> countForStudentsAndPeriod(ActorIdentity actor, List<UUID> studentIds,
                                                     LocalDate fromDate, LocalDate toDate) {
        students.requireProfessional(actor);
        if (studentIds.isEmpty()) {
            return Map.of();
        }
        Map<UUID, Long> counts = new HashMap<>();
        for (ReportAssessmentCount count : assessments.countForStudentsAndPeriod(studentIds, fromDate, toDate)) {
            counts.put(count.studentId(), count.count());
        }
        return Map.copyOf(counts);
    }

    private Page<Assessment> findAuthorizedHistory(ActorIdentity actor, UUID studentId, AssessmentType type,
                                                    LocalDate fromDate, LocalDate toDate, boolean includeArchived,
                                                    int page, int size) {
        Sort sort = Sort.by(Sort.Direction.DESC, "assessmentDate")
                .and(Sort.by(Sort.Direction.DESC, "createdAt"))
                .and(Sort.by(Sort.Direction.DESC, "id"));
        long selectedFrom = (long) page * size;
        long selectedTo = selectedFrom + size;
        long authorizedCount = 0;
        List<Assessment> selected = new ArrayList<>(size);
        int candidatePage = 0;
        Page<Assessment> candidates;
        do {
            candidates = assessments.findHistoryCandidates(studentId, type, fromDate, toDate, includeArchived,
                    PageRequest.of(candidatePage, 100, sort));
            List<UUID> candidateStudentIds = candidates.getContent().stream()
                    .map(Assessment::getStudentId).distinct().toList();
            Set<UUID> assigned = candidateStudentIds.isEmpty()
                    ? Set.of() : students.findAssignedStudentIds(actor, candidateStudentIds);
            for (Assessment candidate : candidates.getContent()) {
                if (assigned.contains(candidate.getStudentId())) {
                    if (authorizedCount >= selectedFrom && authorizedCount < selectedTo) {
                        selected.add(candidate);
                    }
                    authorizedCount++;
                }
            }
            candidatePage++;
        } while (candidates.hasNext());
        return new PageImpl<>(selected, PageRequest.of(page, size, sort), authorizedCount);
    }

    private Assessment findPrevious(UUID previousId, UUID studentId) {
        if (previousId == null) {
            return null;
        }
        Assessment previous = assessments.findById(previousId).orElseThrow(() ->
                new ApiException(HttpStatus.BAD_REQUEST, "INVALID_ASSESSMENT_REFERENCE",
                        "The referenced assessment is not available."));
        if (!previous.getStudentId().equals(studentId)) {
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

    private void requireOwner(ActorIdentity actor, Assessment assessment) {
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
