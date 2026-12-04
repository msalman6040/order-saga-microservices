package com.salman.saga.inventory;

import com.salman.saga.common.events.EventCodec;
import com.salman.saga.common.events.EventEnvelope;
import com.salman.saga.common.events.OrderLine;
import com.salman.saga.common.events.SagaEvents.InventoryRejected;
import com.salman.saga.common.events.SagaEvents.InventoryReserved;
import com.salman.saga.common.events.SagaEvents.PaymentCompleted;
import com.salman.saga.common.events.Topics;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.test.EmbeddedKafkaBroker;
import org.springframework.kafka.test.context.EmbeddedKafka;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = "saga.outbox.poll-ms=100")
@EmbeddedKafka(partitions = 1, bootstrapServersProperty = "spring.kafka.bootstrap-servers",
        topics = {Topics.ORDER_EVENTS, Topics.PAYMENT_EVENTS, Topics.INVENTORY_EVENTS})
class InventorySagaTest {

    @Autowired private ProductRepository products;
    @Autowired private InventoryService service;
    @Autowired private EmbeddedKafkaBroker broker;
    @Autowired private KafkaTemplate<String, String> template;
    @Autowired private EventCodec codec;

    private KafkaTestSupport kafka;

    @BeforeEach
    void connect() {
        kafka = new KafkaTestSupport(broker, template, codec, Topics.INVENTORY_EVENTS);
    }

    @AfterEach
    void disconnect() {
        kafka.close();
    }

    private PaymentCompleted paid(OrderLine... lines) {
        return new PaymentCompleted(UUID.randomUUID(), UUID.randomUUID(), "alice", BigDecimal.TEN, List.of(lines));
    }

    private int available(String sku) {
        return products.findById(sku).orElseThrow().getAvailable();
    }

    @Test
    void reservesStockOnceEvenIfThePaymentEventIsRedelivered() throws Exception {
        int before = available("MS-02");
        PaymentCompleted event = paid(new OrderLine("MS-02", 2, new BigDecimal("49.99")),
                new OrderLine("MS-02", 1, new BigDecimal("49.99")));

        EventEnvelope sent = kafka.publish(Topics.PAYMENT_EVENTS, event.orderId(), PaymentCompleted.TYPE, event);
        kafka.await(event.orderId(), InventoryReserved.TYPE, InventoryReserved.class);
        kafka.redeliver(Topics.PAYMENT_EVENTS, sent);
        Thread.sleep(1_500);

        assertThat(available("MS-02")).isEqualTo(before - 3);
        assertThat(products.findById("MS-02").orElseThrow().getReserved()).isGreaterThanOrEqualTo(3);
    }

    @Test
    void reservationIsAllOrNothing() throws Exception {
        int keyboards = available("KB-01");
        PaymentCompleted event = paid(new OrderLine("KB-01", 1, new BigDecimal("129.99")),
                new OrderLine("HD-03", 1, new BigDecimal("59.00")));

        kafka.publish(Topics.PAYMENT_EVENTS, event.orderId(), PaymentCompleted.TYPE, event);
        InventoryRejected rejected = kafka.await(event.orderId(), InventoryRejected.TYPE, InventoryRejected.class);

        assertThat(rejected.reason()).contains("USB-C Hub");
        assertThat(available("KB-01")).isEqualTo(keyboards);
    }

    @Test
    void unknownProductIsRejectedAndRestockMakesStockAvailable() throws Exception {
        PaymentCompleted unknown = paid(new OrderLine("ZZ-99", 1, BigDecimal.ONE));
        kafka.publish(Topics.PAYMENT_EVENTS, unknown.orderId(), PaymentCompleted.TYPE, unknown);
        assertThat(kafka.await(unknown.orderId(), InventoryRejected.TYPE, InventoryRejected.class).reason())
                .contains("not stocked");

        service.restock("HD-03", 5);
        PaymentCompleted hubs = paid(new OrderLine("HD-03", 5, new BigDecimal("59.00")));
        kafka.publish(Topics.PAYMENT_EVENTS, hubs.orderId(), PaymentCompleted.TYPE, hubs);
        kafka.await(hubs.orderId(), InventoryReserved.TYPE, InventoryReserved.class);
        assertThat(available("HD-03")).isZero();
    }
}
