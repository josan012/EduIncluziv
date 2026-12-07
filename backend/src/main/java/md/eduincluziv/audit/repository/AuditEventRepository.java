package md.eduincluziv.audit.repository;

import jakarta.persistence.criteria.Predicate;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import md.eduincluziv.audit.entity.AuditEvent;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface AuditEventRepository extends JpaRepository<AuditEvent, UUID>, JpaSpecificationExecutor<AuditEvent> {

    default Page<AuditEvent> findFiltered(UUID actorId, String action, String resourceType,
                                          Instant fromTime, Instant toTime, Pageable pageable) {
        Specification<AuditEvent> filter = (root, query, builder) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (actorId != null) predicates.add(builder.equal(root.get("actorUserId"), actorId));
            if (action != null) predicates.add(builder.equal(root.get("action"), action));
            if (resourceType != null) predicates.add(builder.equal(root.get("resourceType"), resourceType));
            if (fromTime != null) predicates.add(builder.greaterThanOrEqualTo(root.<Instant>get("occurredAt"), fromTime));
            if (toTime != null) predicates.add(builder.lessThan(root.<Instant>get("occurredAt"), toTime));
            return builder.and(predicates.toArray(Predicate[]::new));
        };
        return findAll(filter, pageable);
    }
}
