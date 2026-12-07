package md.eduincluziv.document.validator;

import java.util.Locale;
import java.util.Map;
import md.eduincluziv.common.exception.ApiException;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

@Component
@Order(40)
public final class FileTypeValidationHandler extends DocumentValidationHandler {
    private static final Map<String, String> ALLOWED = Map.of("pdf", "application/pdf", "jpg", "image/jpeg",
            "jpeg", "image/jpeg", "png", "image/png");

    @Override protected void validate(DocumentUploadContext context) {
        String filename = context.safeFilename();
        String extension = filename.substring(filename.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
        if (!ALLOWED.containsKey(extension)) reject();
        context.mediaType(ALLOWED.get(extension));
    }

    private void reject() {
        throw new ApiException(HttpStatus.BAD_REQUEST, "DOCUMENT_TYPE_NOT_ALLOWED",
                "The document type is not allowed.");
    }
}
