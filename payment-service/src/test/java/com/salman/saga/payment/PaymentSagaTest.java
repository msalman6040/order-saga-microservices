package com.salman.saga.payment;

import com.salman.saga.common.events.EventCodec;
import com.salman.saga.common.events.EventEnvelope;
import com.salman.saga.common.events.OrderLine;
import com.salman.saga.common.events.SagaEvents.InventoryRejected;
import com.salman.saga.common.events.SagaEvents.OrderCreated;
import com.salman.saga.common.events.SagaEvents.PaymentCompleted;
import com.salman.saga.common.events.SagaEvents.PaymentFailed;
import com.salman.saga.common.events.SagaEvents.PaymentRefunded;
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
class PaymentSagaTest {

    @Autowired private PaymentService service;
    @Autowired private AccountRepository accounts;
    @Autowired private PaymentRepository payments;
    @Autowired private EmbeddedKafkaBroker broker;
    @Autowired private KafkaTemplate<String, String> template;
    @Autowired private EventCodec codec;

    private KafkaTestSupport kafka;

    @BeforeEach
    void connect() {
        kafka = new KafkaTestSupport(broker, template, codec, Topics.PAYMENT_EVENTS);
    }

    @AfterEach
    void disconnect() {
        kafka.close();
    }

    private OrderCreated order(String customer, String total) {
        UUID id = UUID.randomUUID();
        return new OrderCreated(id, customer, List.of(new OrderLine("KB-01", 1, new BigDecimal(total))),
                new BigDecimal(total));
    }

    @Test
    void chargesTheWalletExactlyOnceEvenIfTheEventIsRedelivered() throws Exception {
        service.deposit("dana", new BigDecimal("300.00"));
        OrderCreated order = order("dana", "129.99");

        EventEnvelope sent = kafka.publish(Topics.ORDER_EVENTS, order.orderId(), OrderCreated.TYPE, order);
        PaymentCompleted paid = kafka.await(order.orderId(), PaymentCompleted.TYPE, PaymentCompleted.class);
        assertThat(paid.amount()).isEqualByComparingTo("129.99");
        assertThat(paid.lines()).hasSize(1);

        kafka.redeliver(Topics.ORDER_EVENTS, sent);
        Thread.sleep(1_500);
        assertThat(accounts.findById("dana").orElseThrow().getBalance()).isEqualByComparingTo("170.01");
        assertThat(payments.findByCustomerIdOrderByCreatedAtDesc("dana")).hasSize(1);
    }

    @Test
    void insufficientFundsFailsThePayment() throws Exception {
        OrderCreated order = order("bob", "129.99");
        kafka.publish(Topics.ORDER_EVENTS, order.orderId(), OrderCreated.TYPE, order);

        PaymentFailed failed = kafka.await(order.orderId(), PaymentFailed.TYPE, PaymentFailed.class);
        assertThat(failed.reason()).startsWith("Insufficient funds");
        assertThat(accounts.findById("bob").orElseThrow().getBalance()).isEqualByComparingTo("40.00");
    }

    @Test
    void unknownCustomerFailsThePayment() throws Exception {
        OrderCreated order = order("nobody", "10.00");
        kafka.publish(Topics.ORDER_EVENTS, order.orderId(), OrderCreated.TYPE, order);
        assertThat(kafka.await(order.orderId(), PaymentFailed.TYPE, PaymentFailed.class).reason())
                .contains("No wallet");
    }

    @Test
    void inventoryRejectionTriggersARefund() throws Exception {
        service.deposit("erin", new BigDecimal("100.00"));
        OrderCreated order = order("erin", "59.00");
        kafka.publish(Topics.ORDER_EVENTS, order.orderId(), OrderCreated.TYPE, order);
        kafka.await(order.orderId(), PaymentCompleted.TYPE, PaymentCompleted.class);
        assertThat(accounts.findById("erin").orElseThrow().getBalance()).isEqualByComparingTo("41.00");

        kafka.publish(Topics.INVENTORY_EVENTS, order.orderId(), InventoryRejected.TYPE,
                new InventoryRejected(order.orderId(), "Out of stock"));
        PaymentRefunded refunded = kafka.await(order.orderId(), PaymentRefunded.TYPE, PaymentRefunded.class);
        assertThat(refunded.amount()).isEqualByComparingTo("59.00");
        assertThat(accounts.findById("erin").orElseThrow().getBalance()).isEqualByComparingTo("100.00");
        assertThat(payments.findByOrderId(order.orderId()).orElseThrow().getStatus())
                .isEqualTo(Payment.Status.REFUNDED);
    }
}
