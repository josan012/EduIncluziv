package md.eduincluziv.notification.event;

import md.eduincluziv.common.event.DomainEvent;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Non-critical event receipt metric. It deliberately records event type only, never user/resource identifiers. */
@Component
public final class DomainEventMetricsObserver {
    private static final Logger LOGGER = LoggerFactory.getLogger(DomainEventMetricsObserver.class);
    private final MeterRegistry metrics;
    public DomainEventMetricsObserver(MeterRegistry metrics) { this.metrics = metrics; }

    @EventListener
    public void onDomainEvent(DomainEvent event) {
        try {
            metrics.counter("eduincluziv.domain.events.received", "type", event.getClass().getSimpleName()).increment();
        } catch (RuntimeException failure) {
            LOGGER.warn("Non-critical domain event metric failed; exceptionType={}", failure.getClass().getSimpleName());
        }
    }
}
