package com.salman.saga.common.outbox;

import com.salman.saga.common.events.EventCodec;
import com.salman.saga.common.events.EventEnvelope;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;

/** Records an event in the outbox. Must run inside the caller's transaction (enforced with MANDATORY). */
@Component
public class OutboxWriter {

    private final OutboxRepository repository;
    private final EventCodec codec;
    private final Clock clock;

    public OutboxWriter(OutboxRepository repository, EventCodec codec, Clock clock) {
        this.repository = repository;
        this.codec = codec;
        this.clock = clock;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public UUID write(String topic, UUID orderId, String eventType, Object payload) {
        UUID eventId = UUID.randomUUID();
        Instant now = clock.instant();
        EventEnvelope envelope = new EventEnvelope(eventId, eventType, orderId.toString(), now, codec.write(payload));
        repository.save(new OutboxEvent(eventId, topic, orderId.toString(), eventType, codec.write(envelope), now));
        return eventId;
    }
}
