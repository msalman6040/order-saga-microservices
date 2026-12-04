package com.salman.saga.common.inbox;

import com.salman.saga.common.events.EventEnvelope;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;

/**
 * Idempotent consumer. Call {@link #firstDelivery} at the start of the handler's transaction:
 * it returns false for an event that was already processed. The marker row commits atomically with the
 * handler's changes, and if two copies race, the primary key makes one transaction fail and retry,
 * after which it sees the marker and skips.
 */
@Component
public class InboxGuard {

    private final ProcessedEventRepository repository;
    private final Clock clock;

    public InboxGuard(ProcessedEventRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public boolean firstDelivery(EventEnvelope envelope) {
        if (repository.existsById(envelope.eventId())) {
            return false;
        }
        repository.saveAndFlush(new ProcessedEvent(envelope.eventId(), envelope.eventType(), clock.instant()));
        return true;
    }
}
