package md.eduincluziv.appointment.infrastructure;

import java.sql.PreparedStatement;
import java.util.UUID;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
public class PostgresAppointmentConflictLock {

    private final JdbcTemplate jdbc;

    public PostgresAppointmentConflictLock(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void lockSpecialistSchedule(UUID specialistId) {
        jdbc.execute((ConnectionCallback<Void>) connection -> {
            try (PreparedStatement statement = connection.prepareStatement(
                    "select pg_advisory_xact_lock(hashtextextended(cast(? as text), 0))")) {
                statement.setString(1, specialistId.toString());
                statement.execute();
            }
            return null;
        });
    }
}
