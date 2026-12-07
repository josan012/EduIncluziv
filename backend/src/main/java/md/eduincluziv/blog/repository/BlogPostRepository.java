package md.eduincluziv.blog.repository;

import java.util.Optional;
import java.util.UUID;
import md.eduincluziv.blog.domain.BlogPostStatus;
import md.eduincluziv.blog.entity.BlogPost;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface BlogPostRepository extends JpaRepository<BlogPost, UUID>, JpaSpecificationExecutor<BlogPost> {
    Optional<BlogPost> findByIdAndStatus(UUID id, BlogPostStatus status);
}
