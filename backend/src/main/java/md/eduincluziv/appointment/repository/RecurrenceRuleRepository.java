package md.eduincluziv.appointment.repository;

import java.util.UUID;
import md.eduincluziv.appointment.entity.RecurrenceRule;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RecurrenceRuleRepository extends JpaRepository<RecurrenceRule, UUID> {
}
