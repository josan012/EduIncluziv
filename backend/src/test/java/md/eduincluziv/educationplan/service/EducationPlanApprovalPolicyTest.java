package md.eduincluziv.educationplan.service;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import md.eduincluziv.audit.service.AuditService;
import md.eduincluziv.common.exception.ApiException;
import md.eduincluziv.educationplan.domain.ActivePlanState;
import md.eduincluziv.educationplan.domain.ArchivedPlanState;
import md.eduincluziv.educationplan.domain.CompletedPlanState;
import md.eduincluziv.educationplan.domain.DraftPlanState;
import md.eduincluziv.educationplan.domain.EducationPlanStateResolver;
import md.eduincluziv.educationplan.domain.EducationPlanStatus;
import md.eduincluziv.educationplan.domain.EducationPlanType;
import md.eduincluziv.educationplan.domain.PendingApprovalPlanState;
import md.eduincluziv.educationplan.domain.PlanTransitionAction;
import md.eduincluziv.educationplan.dto.PlanTransitionRequest;
import md.eduincluziv.educationplan.entity.EducationPlan;
import md.eduincluziv.educationplan.mapper.EducationPlanMapper;
import md.eduincluziv.educationplan.mapper.ObjectiveMapper;
import md.eduincluziv.educationplan.mapper.ProgressEntryMapper;
import md.eduincluziv.educationplan.repository.EducationPlanRepository;
import md.eduincluziv.educationplan.repository.ObjectiveRepository;
import md.eduincluziv.educationplan.repository.ProgressEntryRepository;
import md.eduincluziv.educationplan.validator.EducationPlanValidator;
import md.eduincluziv.security.AuthenticatedUser;
import md.eduincluziv.student.entity.Student;
import md.eduincluziv.student.repository.StudentRepository;
import md.eduincluziv.student.service.StudentAccessPolicy;
import md.eduincluziv.user.domain.Role;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class EducationPlanApprovalPolicyTest {
    @Test
    void deniesApprovalWhenNoInstitutionalApproverPolicyExists() {
        Instant now = Instant.parse("2026-01-01T00:00:00Z");
        UUID specialistId = UUID.randomUUID();
        AuthenticatedUser actor = new AuthenticatedUser(specialistId, "specialist@example.org", "Specialist",
                "hash", Role.PSYCHOLOGIST);
        Student student = new Student("APPROVAL-UNIT-1", "Fictional", "Learner", LocalDate.of(2014, 1, 1),
                md.eduincluziv.student.domain.StudentStatus.CES, null, specialistId, now);
        EducationPlan plan = new EducationPlan(student, specialistId, EducationPlanType.INDIVIDUAL_EDUCATIONAL,
                "Plan", "", "2026-2027", LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31), now);
        plan.transitionTo(EducationPlanStatus.PENDING_APPROVAL, now);
        UUID planId = plan.getId();

        EducationPlanRepository plans = mock(EducationPlanRepository.class);
        given(plans.findAccessibleForUpdate(planId, specialistId)).willReturn(Optional.of(plan));
        StudentAccessPolicy accessPolicy = mock(StudentAccessPolicy.class);
        EducationPlanService service = new EducationPlanService(plans, mock(ObjectiveRepository.class),
                mock(ProgressEntryRepository.class), mock(StudentRepository.class), accessPolicy,
                new EducationPlanStateResolver(List.of(new DraftPlanState(), new PendingApprovalPlanState(),
                        new ActivePlanState(), new CompletedPlanState(), new ArchivedPlanState())),
                new EducationPlanValidator(), mock(EducationPlanMapper.class), mock(ObjectiveMapper.class),
                mock(ProgressEntryMapper.class), mock(AuditService.class), Clock.systemUTC());

        assertThatThrownBy(() -> service.transition(actor, planId,
                new PlanTransitionRequest(PlanTransitionAction.APPROVE, 0L)))
                .isInstanceOf(ApiException.class)
                .satisfies(error -> {
                    ApiException apiException = (ApiException) error;
                    org.assertj.core.api.Assertions.assertThat(apiException.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    org.assertj.core.api.Assertions.assertThat(apiException.getCode())
                            .isEqualTo("PLAN_APPROVAL_POLICY_UNCONFIGURED");
                });
    }
}
