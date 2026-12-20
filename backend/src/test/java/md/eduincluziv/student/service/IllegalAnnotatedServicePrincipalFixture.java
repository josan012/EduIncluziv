package md.eduincluziv.student.service;

import md.eduincluziv.security.AuthenticatedUser;
import org.springframework.web.bind.annotation.RestController;

@RestController
public final class IllegalAnnotatedServicePrincipalFixture {
    private AuthenticatedUser actor;
}
