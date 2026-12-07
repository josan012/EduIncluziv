package md.eduincluziv.blog.dto;
import java.time.Instant;import java.util.UUID;
public record BlogAttachmentResponse(UUID id,String originalFilename,String mediaType,long fileSize,Instant createdAt){}
