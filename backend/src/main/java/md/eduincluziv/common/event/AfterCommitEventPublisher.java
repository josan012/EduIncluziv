package md.eduincluziv.common.event;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Publishes in-process domain events only after their owning transaction commits. */
@Component
public final class AfterCommitEventPublisher {
    private static final Logger LOGGER = LoggerFactory.getLogger(AfterCommitEventPublisher.class);
    private final ApplicationEventPublisher publisher;

    public AfterCommitEventPublisher(ApplicationEventPublisher publisher) {
        this.publisher = publisher;
    }

    public void publish(DomainEvent event) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override public void afterCommit() { publishSafely(event); }
            });
        } else {
            publishSafely(event);
        }
    }

    private void publishSafely(DomainEvent event) {
        try {
            publisher.publishEvent(event);
        } catch (RuntimeException failure) {
            LOGGER.warn("Post-commit event dispatch failed; eventType={}, exceptionType={}",
                    event.getClass().getSimpleName(), failure.getClass().getSimpleName());
        }
    }
}
