package md.eduincluziv.security;

import md.eduincluziv.common.logging.RequestCorrelationFilter;
import md.eduincluziv.student.api.ValidStudentQueryFixture;

public final class SecurityUnapprovedOwnerApiFixture {
    private RequestCorrelationFilter commonImplementation;
    private ValidStudentQueryFixture unapprovedStudentApi;
}
