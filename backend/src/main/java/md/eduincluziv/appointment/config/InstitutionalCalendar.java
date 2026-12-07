package md.eduincluziv.appointment.config;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.zone.ZoneOffsetTransition;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class InstitutionalCalendar {

    private final ZoneId zoneId;

    public InstitutionalCalendar(@Value("${APPLICATION_TIME_ZONE:Europe/Chisinau}") String zoneId) {
        this.zoneId = ZoneId.of(zoneId);
    }

    public ZoneId zoneId() {
        return zoneId;
    }

    public Instant resolve(LocalDateTime localDateTime) {
        List<ZoneOffset> validOffsets = zoneId.getRules().getValidOffsets(localDateTime);
        if (validOffsets.size() == 1) {
            return localDateTime.toInstant(validOffsets.getFirst());
        }
        if (validOffsets.size() > 1) {
            return localDateTime.toInstant(validOffsets.getFirst());
        }
        ZoneOffsetTransition gap = zoneId.getRules().getTransition(localDateTime);
        return gap.getInstant();
    }

    public Instant startOfDay(LocalDate date) {
        return date.atStartOfDay(zoneId).toInstant();
    }

    public Instant startOfNextDay(LocalDate date) {
        return date.plusDays(1).atStartOfDay(zoneId).toInstant();
    }
}
