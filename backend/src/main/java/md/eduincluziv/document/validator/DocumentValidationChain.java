package md.eduincluziv.document.validator;

import java.util.Comparator;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public final class DocumentValidationChain {
    private final DocumentValidationHandler first;

    public DocumentValidationChain(List<DocumentValidationHandler> handlers) {
        List<DocumentValidationHandler> ordered = handlers.stream()
                .sorted(Comparator.comparingInt(handler -> handler.getClass()
                        .getAnnotation(org.springframework.core.annotation.Order.class).value()))
                .toList();
        if (ordered.size() != 5) throw new IllegalStateException("The document validation chain is incomplete.");
        for (int index = 0; index < ordered.size() - 1; index++) ordered.get(index).setNext(ordered.get(index + 1));
        first = ordered.getFirst();
    }

    public void validate(DocumentUploadContext context) { first.handle(context); }
}
