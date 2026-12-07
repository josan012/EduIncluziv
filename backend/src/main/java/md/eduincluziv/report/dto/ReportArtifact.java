package md.eduincluziv.report.dto;

public record ReportArtifact(byte[] content, String filename, String mediaType) {
    public ReportArtifact { content = content.clone(); }
    @Override public byte[] content() { return content.clone(); }
}
