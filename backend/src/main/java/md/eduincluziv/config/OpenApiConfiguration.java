package md.eduincluziv.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.parameters.Parameter;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import java.util.Set;
import java.util.Map;
import md.eduincluziv.auth.controller.AuthController;
import org.springdoc.core.customizers.OperationCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.method.HandlerMethod;

@Configuration
public class OpenApiConfiguration {
    private static final String SESSION_SCHEME = "sessionCookie";
    private static final String CSRF_HEADER = "X-XSRF-TOKEN";
    private static final Set<String> PUBLIC_AUTH_METHODS = Set.of(
            "register", "resendVerification", "verifyEmail", "requestRecovery",
            "completeRecovery", "login", "completeMfaLogin");

    @Bean
    OpenAPI eduIncluzivOpenApi() {
        SecurityScheme session = new SecurityScheme()
                .type(SecurityScheme.Type.APIKEY)
                .in(SecurityScheme.In.COOKIE)
                .name("SESSION")
                .description("HttpOnly server-side Spring Session cookie. Browser clients must send credentialed requests.");
        return new OpenAPI()
                .info(new Info()
                        .title("EduIncluziv API")
                        .version("v1")
                        .description("Client-server REST API. Resource-level authorization is enforced by the backend. "
                                + "Unsafe requests require the CSRF token obtained from GET /api/v1/auth/csrf "
                                + "in the X-XSRF-TOKEN header. See docs/frontend-integration.md for role and resource policy."))
                .components(new Components().addSecuritySchemes(SESSION_SCHEME, session));
    }

    @Bean
    OperationCustomizer sessionAndCsrfContract() {
        return (operation, handlerMethod) -> {
            HttpMethod method = httpMethod(handlerMethod);
            if (!isPublic(handlerMethod)) {
                operation.addSecurityItem(new SecurityRequirement().addList(SESSION_SCHEME));
            }
            if (isUnsafe(method)) {
                operation.addParametersItem(new Parameter()
                        .in("header")
                        .name(CSRF_HEADER)
                        .required(true)
                        .description("CSRF token returned by GET /api/v1/auth/csrf."));
            }
            documentResponses(operation, handlerMethod);
            return operation;
        };
    }

    private void documentResponses(io.swagger.v3.oas.models.Operation operation, HandlerMethod handler) {
        String methodName = handler.getMethod().getName();
        Class<?> returnType = handler.getMethod().getReturnType();
        org.springframework.web.bind.annotation.ResponseStatus declaredStatus =
                handler.getMethodAnnotation(org.springframework.web.bind.annotation.ResponseStatus.class);
        boolean noContent = (declaredStatus != null
                && declaredStatus.code() == org.springframework.http.HttpStatus.NO_CONTENT)
                || (org.springframework.http.ResponseEntity.class.isAssignableFrom(returnType)
                && handler.getMethod().getGenericReturnType().getTypeName().contains("Void"));
        boolean created = org.springframework.http.ResponseEntity.class.isAssignableFrom(returnType)
                && Set.of("create", "assign", "upload", "createObjective", "addProgress")
                        .contains(methodName);
        String successStatus = noContent ? "204" : created ? "201" : null;
        if (successStatus != null) {
            ApiResponse success = noContent
                    ? new ApiResponse().description("Operation completed successfully; no response body.")
                    : operation.getResponses().getOrDefault("200", new ApiResponse().description("Created."));
            success.setDescription(noContent ? "Operation completed successfully; no response body." : "Resource created.");
            operation.getResponses().remove("200");
            operation.getResponses().addApiResponse(successStatus, success);
        }
        Schema<?> problem = new Schema<>().type("object").addProperties("type", new Schema<>().type("string"))
                .addProperties("title", new Schema<>().type("string"))
                .addProperties("status", new Schema<>().type("integer"))
                .addProperties("detail", new Schema<>().type("string"))
                .addProperties("instance", new Schema<>().type("string"))
                .addProperties("code", new Schema<>().type("string"))
                .addProperties("fieldErrors", new Schema<>().type("array").items(new Schema<>().type("object")));
        Map<String, String> errors = new java.util.LinkedHashMap<>();
        errors.put("400", "Invalid request or domain validation failure.");
        errors.put("401", "Authentication is required or the session is no longer valid.");
        errors.put("403", "The caller is not authorized for this operation or resource.");
        errors.put("500", "An unexpected server error occurred.");
        if (operationPath(handler).contains("{")) {
            errors.put("404", "The resource does not exist or is not visible to this caller.");
        }
        if (httpMethod(handler) == HttpMethod.POST || httpMethod(handler) == HttpMethod.PUT
                || httpMethod(handler) == HttpMethod.PATCH) {
            errors.put("409", "The request conflicts with current resource state or version.");
        }
        if (isRateLimited(httpMethod(handler), operationPath(handler))) {
            errors.put("429", "The caller has exceeded a request rate limit.");
        }
        errors.forEach((status, description) -> {
            if (!operation.getResponses().containsKey(status)) {
                operation.getResponses().addApiResponse(status,
                        new ApiResponse().description(description).content(new Content().addMediaType(
                                "application/problem+json", new MediaType().schema(problem))));
            }
        });
        if (httpMethod(handler) == HttpMethod.POST || httpMethod(handler) == HttpMethod.PUT
                || httpMethod(handler) == HttpMethod.PATCH) {
            operation.getResponses().addApiResponse("415", new ApiResponse()
                    .description("The request media type is unsupported.")
                    .content(new Content().addMediaType("application/problem+json", new MediaType().schema(problem))));
        }
        if (java.util.Arrays.stream(handler.getMethod().getParameterTypes())
                .anyMatch(type -> org.springframework.web.multipart.MultipartFile.class.isAssignableFrom(type))) {
            operation.getResponses().addApiResponse("413", new ApiResponse()
                    .description("The uploaded request exceeds the configured size limit.")
                    .content(new Content().addMediaType("application/problem+json", new MediaType().schema(problem))));
        }
    }

    private String operationPath(HandlerMethod handler) {
        RequestMapping base = handler.getBeanType().getAnnotation(RequestMapping.class);
        String basePath = base == null || base.value().length == 0 ? "" : base.value()[0];
        String methodPath = "";
        PostMapping post = handler.getMethodAnnotation(PostMapping.class);
        PutMapping put = handler.getMethodAnnotation(PutMapping.class);
        PatchMapping patch = handler.getMethodAnnotation(PatchMapping.class);
        DeleteMapping delete = handler.getMethodAnnotation(DeleteMapping.class);
        org.springframework.web.bind.annotation.GetMapping get =
                handler.getMethodAnnotation(org.springframework.web.bind.annotation.GetMapping.class);
        if (post != null && post.value().length > 0) methodPath = post.value()[0];
        else if (put != null && put.value().length > 0) methodPath = put.value()[0];
        else if (patch != null && patch.value().length > 0) methodPath = patch.value()[0];
        else if (delete != null && delete.value().length > 0) methodPath = delete.value()[0];
        else if (get != null && get.value().length > 0) methodPath = get.value()[0];
        return (basePath + "/" + methodPath).replaceAll("/+", "/").replaceAll("/$", "");
    }

    private boolean isRateLimited(HttpMethod method, String path) {
        return (method == HttpMethod.GET && path.equals("/api/v1/dashboard"))
                || (method == HttpMethod.POST && Set.of("/api/v1/auth/registrations",
                        "/api/v1/auth/password-recovery", "/api/v1/auth/sessions",
                        "/api/v1/auth/sessions/mfa", "/api/v1/auth/email-verification/resend",
                        "/api/v1/auth/email-verification/complete", "/api/v1/auth/password-recovery/complete",
                        "/api/v1/auth/mfa/enrollments/confirmation").contains(path))
                || (method == HttpMethod.PUT && path.equals("/api/v1/auth/password"))
                || (method == HttpMethod.DELETE && path.equals("/api/v1/auth/mfa"));
    }

    private boolean isPublic(HandlerMethod handler) {
        return handler.getBeanType() == AuthController.class
                && ("csrf".equals(handler.getMethod().getName())
                || PUBLIC_AUTH_METHODS.contains(handler.getMethod().getName()));
    }

    private HttpMethod httpMethod(HandlerMethod handler) {
        if (handler.hasMethodAnnotation(PostMapping.class)) return HttpMethod.POST;
        if (handler.hasMethodAnnotation(PutMapping.class)) return HttpMethod.PUT;
        if (handler.hasMethodAnnotation(PatchMapping.class)) return HttpMethod.PATCH;
        if (handler.hasMethodAnnotation(DeleteMapping.class)) return HttpMethod.DELETE;
        return HttpMethod.GET;
    }

    private boolean isUnsafe(HttpMethod method) {
        return method == HttpMethod.POST || method == HttpMethod.PUT
                || method == HttpMethod.PATCH || method == HttpMethod.DELETE;
    }
}
