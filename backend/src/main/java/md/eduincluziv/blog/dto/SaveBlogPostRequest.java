package md.eduincluziv.blog.dto;
import java.util.Set; import md.eduincluziv.user.domain.Role; import jakarta.validation.constraints.NotBlank; import jakarta.validation.constraints.Size;
public record SaveBlogPostRequest(@NotBlank @Size(max=200) String title, @NotBlank @Size(max=30000) String bodyHtml, Set<Role> visibleRoles) {}
