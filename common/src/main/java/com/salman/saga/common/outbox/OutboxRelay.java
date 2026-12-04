package com.salman.saga.common.outbox;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Polls the outbox and publishes unsent events to Kafka in creation order. A row is marked published only after
 * the broker acknowledges it, so a crash in between causes a redelivery, never a loss (at-least-once).
 * Consumers make redeliveries harmless with the idempotent inbox.
 *
 * <p>If a send fails, the batch stops so later events never overtake earlier ones; the next poll retries.
 * (A production system might use Debezium change-data-capture instead of polling.)
 */
@Component
public class OutboxRelay {

    private static final Logger log = LoggerFactory.getLogger(OutboxRelay.class);

    private final OutboxRepository repository;
    private final KafkaTemplate<String, String> kafka;
    private final Clock clock;

    public OutboxRelay(OutboxRepository repository, KafkaTemplate<String, String> kafka, Clock clock) {
        this.repository = repository;
        this.kafka = kafka;
        this.clock = clock;
    }

    @Scheduled(fixedDelayString = "${saga.outbox.poll-ms:250}")
    @Transactional
    public int publishPending() {
        List<OutboxEvent> batch = repository.findTop100ByPublishedAtIsNullOrderByCreatedAtAsc();
        int sent = 0;
        for (OutboxEvent event : batch) {
            try {
                kafka.send(event.getTopic(), event.getAggregateId(), event.getEnvelopeJson()).get(10, TimeUnit.SECONDS);
            } catch (Exception e) {
                log.warn("Kafka unavailable, {} event(s) will be retried: {}", batch.size() - sent, e.toString());
                if (e instanceof InterruptedException) {
                    Thread.currentThread().interrupt();
                }
                break;
            }
            event.markPublished(clock.instant());
            sent++;
        }
        if (sent > 0) {
            log.debug("Published {} outbox event(s)", sent);
        }
        return sent;
    }
}
