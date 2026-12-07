package md.eduincluziv.document.validator;

import md.eduincluziv.student.service.StudentAccessPolicy;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

@Component
@Order(10)
public final class DocumentAccessValidationHandler extends DocumentValidationHandler {
    private final StudentAccessPolicy accessPolicy;
    public DocumentAccessValidationHandler(StudentAccessPolicy accessPolicy) { this.accessPolicy = accessPolicy; }
    @Override protected void validate(DocumentUploadContext context) {
        accessPolicy.requireStudentAssignment(context.actor(), context.studentId());
    }
}
