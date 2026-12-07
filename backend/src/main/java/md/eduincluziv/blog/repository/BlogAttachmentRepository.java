package md.eduincluziv.blog.repository;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import md.eduincluziv.blog.entity.BlogAttachment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;

public interface BlogAttachmentRepository extends JpaRepository<BlogAttachment, UUID> {
    List<BlogAttachment> findAllByPostIdOrderByCreatedAtAscIdAsc(UUID postId);
    Page<BlogAttachment> findAllByPostIdOrderByCreatedAtAscIdAsc(UUID postId, Pageable pageable);
    Optional<BlogAttachment> findByIdAndPostId(UUID id, UUID postId);
    @Query("select attachment.storageKey from BlogAttachment attachment")
    Set<String> findAllStorageKeys();
}
