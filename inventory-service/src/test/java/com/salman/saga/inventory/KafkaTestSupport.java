package com.salman.saga.inventory;

import com.salman.saga.common.events.EventCodec;
import com.salman.saga.common.events.EventEnvelope;
import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.springframework.kafka.core.DefaultKafkaConsumerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.test.EmbeddedKafkaBroker;
import org.springframework.kafka.test.utils.KafkaTestUtils;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/** Publishes saga events as another service would, and waits for this service's replies. */
final class KafkaTestSupport implements AutoCloseable {

    private final KafkaTemplate<String, String> template;
    private final EventCodec codec;
    private final Consumer<String, String> consumer;

    KafkaTestSupport(EmbeddedKafkaBroker broker, KafkaTemplate<String, String> template, EventCodec codec,
                     String replyTopic) {
        this.template = template;
        this.codec = codec;
        Map<String, Object> props = KafkaTestUtils.consumerProps("test-" + UUID.randomUUID(), "true", broker);
        this.consumer = new DefaultKafkaConsumerFactory<>(props, new StringDeserializer(), new StringDeserializer())
                .createConsumer();
        broker.consumeFromAnEmbeddedTopic(consumer, replyTopic);
    }

    EventEnvelope publish(String topic, UUID orderId, String type, Object payload) throws Exception {
        EventEnvelope envelope = new EventEnvelope(UUID.randomUUID(), type, orderId.toString(), Instant.now(),
                codec.write(payload));
        redeliver(topic, envelope);
        return envelope;
    }

    void redeliver(String topic, EventEnvelope envelope) throws Exception {
        template.send(topic, envelope.orderId(), codec.write(envelope)).get();
    }

    /** Waits for the reply event of the given type for this order. */
    <T> T await(UUID orderId, String type, Class<T> payloadType) {
        long deadline = System.currentTimeMillis() + 20_000;
        while (System.currentTimeMillis() < deadline) {
            for (ConsumerRecord<String, String> record : consumer.poll(Duration.ofMillis(250))) {
                EventEnvelope envelope = codec.readEnvelope(record.value());
                if (envelope.orderId().equals(orderId.toString()) && envelope.eventType().equals(type)) {
                    return codec.payload(envelope, payloadType);
                }
            }
        }
        throw new AssertionError("No " + type + " for order " + orderId + " within 20 s");
    }

    @Override
    public void close() {
        consumer.close();
    }
}
