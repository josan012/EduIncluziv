package md.eduincluziv.regulation.repository;

import java.util.ArrayList;
import java.util.Locale;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;
import md.eduincluziv.regulation.domain.RegulationCategory;
import md.eduincluziv.regulation.domain.RegulationStatus;
import md.eduincluziv.regulation.entity.Regulation;
import md.eduincluziv.user.domain.Role;
import org.springframework.data.jpa.domain.Specification;

public final class RegulationSpecifications {

    private RegulationSpecifications() {
    }

    public static Specification<Regulation> visibleTo(Role role, RegulationCategory category, String title) {
        return (root, query, criteriaBuilder) -> {
            var visibleRole = root.join("visibleRoles", JoinType.LEFT);
            query.distinct(true);

            var predicates = new ArrayList<Predicate>();
            predicates.add(criteriaBuilder.equal(root.get("status"), RegulationStatus.ACTIVE));
            if (role != Role.ADMIN) {
                predicates.add(criteriaBuilder.or(
                        visibleRole.isNull(), criteriaBuilder.equal(visibleRole, role)));
            }
            if (category != null) {
                predicates.add(criteriaBuilder.equal(root.get("category"), category));
            }
            if (title != null) {
                predicates.add(criteriaBuilder.like(criteriaBuilder.lower(root.get("title")),
                        "%" + title.toLowerCase(Locale.ROOT) + "%"));
            }
            return criteriaBuilder.and(predicates.toArray(jakarta.persistence.criteria.Predicate[]::new));
        };
    }
}
