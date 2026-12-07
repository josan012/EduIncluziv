package md.eduincluziv.document.validator;

import md.eduincluziv.common.exception.ApiException;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

@Component
@Order(30)
public final class FilenameValidationHandler extends DocumentValidationHandler {
    @Override protected void validate(DocumentUploadContext context) {
        String name = context.file().getOriginalFilename();
        if (name == null || name.isBlank() || name.length() > 255 || name.contains("/") || name.contains("\\")
                || name.equals(".") || name.equals("..") || name.chars().anyMatch(Character::isISOControl)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "DOCUMENT_FILENAME_NOT_ALLOWED",
                    "The document filename is not allowed.");
        }
        String normalized = name.strip();
        if (!normalized.matches("[\\p{L}\\p{N}][\\p{L}\\p{N} _().-]{0,250}\\.[A-Za-z0-9]{1,10}")) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "DOCUMENT_FILENAME_NOT_ALLOWED",
                    "The document filename is not allowed.");
        }
        context.safeFilename(normalized);
    }
}
