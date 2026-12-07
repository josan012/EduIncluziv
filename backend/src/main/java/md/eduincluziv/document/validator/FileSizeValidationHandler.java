package md.eduincluziv.document.validator;

import md.eduincluziv.common.exception.ApiException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

@Component
@Order(20)
public final class FileSizeValidationHandler extends DocumentValidationHandler {
    private final long maxBytes;
    public FileSizeValidationHandler(@Value("${app.documents.max-size-bytes:10485760}") long maxBytes) {
        this.maxBytes = Math.min(maxBytes, 10_485_760L);
    }
    @Override protected void validate(DocumentUploadContext context) {
        long size = context.file().getSize();
        if (size <= 0 || size > maxBytes) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "DOCUMENT_SIZE_NOT_ALLOWED",
                    "The document is empty or exceeds the configured size limit.");
        }
    }
}
