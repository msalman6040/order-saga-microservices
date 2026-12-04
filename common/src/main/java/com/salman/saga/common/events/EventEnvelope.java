package com.salman.saga.common.events;

import java.time.Instant;
import java.util.UUID;

/**
 * Wire format for every Kafka message. {@code eventId} is unique per event and is what consumers use to
 * detect redeliveries; {@code payload} is the event record as JSON.
 */
public record EventEnvelope(UUID eventId, String eventType, String orderId, Instant occurredAt, String payload) {
}
