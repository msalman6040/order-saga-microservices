package com.salman.saga.common;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.salman.saga.common.events.EventCodec;
import com.salman.saga.common.events.EventEnvelope;
import com.salman.saga.common.events.OrderLine;
import com.salman.saga.common.events.SagaEvents.OrderCreated;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class EventCodecTest {

    private final EventCodec codec = new EventCodec(new ObjectMapper().findAndRegisterModules()
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS));

    @Test
    void envelopesAndPayloadsRoundTrip() {
        OrderCreated event = new OrderCreated(UUID.randomUUID(), "alice",
                List.of(new OrderLine("KB-01", 2, new BigDecimal("129.99"))), new BigDecimal("259.98"));
        EventEnvelope envelope = new EventEnvelope(UUID.randomUUID(), OrderCreated.TYPE, event.orderId().toString(),
                Instant.parse("2026-12-03T20:00:00Z"), codec.write(event));

        EventEnvelope back = codec.readEnvelope(codec.write(envelope));
        assertThat(back).isEqualTo(envelope);
        assertThat(codec.payload(back, OrderCreated.class)).isEqualTo(event);
        assertThat(event.lines().get(0).lineTotal()).isEqualByComparingTo("259.98");
    }

    @Test
    void malformedMessagesAreReportedAsNonRetryable() {
        assertThatThrownBy(() -> codec.readEnvelope("{not json"))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
