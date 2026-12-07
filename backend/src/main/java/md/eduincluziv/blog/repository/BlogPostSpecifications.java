package md.eduincluziv.blog.repository;

import java.time.Instant;
import java.util.ArrayList;
import java.util.UUID;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;
import md.eduincluziv.blog.domain.BlogPostStatus;
import md.eduincluziv.blog.entity.BlogPost;
import md.eduincluziv.user.domain.Role;
import org.springframework.data.jpa.domain.Specification;

public final class BlogPostSpecifications {

    private BlogPostSpecifications() {
    }

    public static Specification<BlogPost> visibleTo(UUID actorId, Role role, BlogPostStatus status,
                                                    UUID authorId, Instant publishedFrom, Instant publishedTo) {
        return (root, query, criteriaBuilder) -> {
            var visibleRole = root.join("visibleRoles", JoinType.LEFT);
            query.distinct(true);

            var ownPost = criteriaBuilder.equal(root.get("authorUserId"), actorId);
            var roleVisiblePublishedPost = criteriaBuilder.and(
                    criteriaBuilder.equal(root.get("status"), BlogPostStatus.PUBLISHED),
                    criteriaBuilder.or(visibleRole.isNull(), criteriaBuilder.equal(visibleRole, role)));
            var visibility = role == Role.ADMIN
                    ? criteriaBuilder.conjunction()
                    : criteriaBuilder.or(ownPost, roleVisiblePublishedPost);

            var predicates = new ArrayList<Predicate>();
            predicates.add(visibility);
            if (status != null) {
                predicates.add(criteriaBuilder.equal(root.get("status"), status));
            }
            if (authorId != null) {
                predicates.add(criteriaBuilder.equal(root.get("authorUserId"), authorId));
            }
            if (publishedFrom != null) {
                predicates.add(criteriaBuilder.greaterThanOrEqualTo(root.get("publishedAt"), publishedFrom));
            }
            if (publishedTo != null) {
                predicates.add(criteriaBuilder.lessThan(root.get("publishedAt"), publishedTo));
            }
            return criteriaBuilder.and(predicates.toArray(jakarta.persistence.criteria.Predicate[]::new));
        };
    }
}
