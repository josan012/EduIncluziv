package md.eduincluziv.document.validator;

public abstract class DocumentValidationHandler {
    private DocumentValidationHandler next;

    public final void setNext(DocumentValidationHandler next) { this.next = next; }

    public final void handle(DocumentUploadContext context) {
        validate(context);
        if (next != null) next.handle(context);
    }

    protected abstract void validate(DocumentUploadContext context);
}
