package md.eduincluziv.document.validator;

import java.io.IOException;
import md.eduincluziv.common.exception.ApiException;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

@Component
@Order(50)
public final class FileContentValidationHandler extends DocumentValidationHandler {
    @Override protected void validate(DocumentUploadContext context) {
        try {
            byte[] bytes = context.file().getBytes();
            if (!matches(context.mediaType(), bytes)) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "DOCUMENT_CONTENT_MISMATCH",
                        "The document content does not match its allowed media type.");
            }
            context.bytes(bytes);
        } catch (IOException exception) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "DOCUMENT_CONTENT_UNREADABLE",
                    "The uploaded document could not be read.");
        }
    }

    private boolean matches(String mediaType, byte[] bytes) {
        if (bytes.length < 8) return false;
        if ("application/pdf".equals(mediaType)) {
            return startsWith(bytes, new byte[] {'%', 'P', 'D', 'F', '-'}) && contains(bytes, "%%EOF");
        }
        if ("image/png".equals(mediaType)) {
            return startsWith(bytes, new byte[] {(byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10});
        }
        return "image/jpeg".equals(mediaType) && bytes[0] == (byte) 0xff && bytes[1] == (byte) 0xd8
                && bytes[2] == (byte) 0xff;
    }

    private boolean startsWith(byte[] bytes, byte[] prefix) {
        if (bytes.length < prefix.length) return false;
        for (int index = 0; index < prefix.length; index++) if (bytes[index] != prefix[index]) return false;
        return true;
    }

    private boolean contains(byte[] bytes, String marker) {
        byte[] expected = marker.getBytes(java.nio.charset.StandardCharsets.US_ASCII);
        outer: for (int start = 0; start <= bytes.length - expected.length; start++) {
            for (int offset = 0; offset < expected.length; offset++) {
                if (bytes[start + offset] != expected[offset]) continue outer;
            }
            return true;
        }
        return false;
    }
}
