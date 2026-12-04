package com.salman.saga.order;

import com.salman.saga.common.events.EventCodec;
import com.salman.saga.common.events.EventEnvelope;
import com.salman.saga.common.events.SagaEvents.InventoryRejected;
import com.salman.saga.common.events.SagaEvents.InventoryReserved;
import com.salman.saga.common.events.SagaEvents.OrderCreated;
import com.salman.saga.common.events.SagaEvents.PaymentCompleted;
import com.salman.saga.common.events.SagaEvents.PaymentFailed;
import com.salman.saga.common.events.SagaEvents.PaymentRefunded;
import com.salman.saga.common.events.Topics;
import com.salman.saga.order.Dtos.LineRequest;
import com.salman.saga.order.Dtos.PlaceOrderRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.test.EmbeddedKafkaBroker;
import org.springframework.kafka.test.context.EmbeddedKafka;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "saga.outbox.poll-ms=100")
@AutoConfigureMockMvc
@EmbeddedKafka(partitions = 1, bootstrapServersProperty = "spring.kafka.bootstrap-servers",
        topics = {Topics.ORDER_EVENTS, Topics.PAYMENT_EVENTS, Topics.INVENTORY_EVENTS})
class OrderSagaTest {

    @Autowired private OrderService service;
    @Autowired private MockMvc mvc;
    @Autowired private EmbeddedKafkaBroker broker;
    @Autowired private KafkaTemplate<String, String> template;
    @Autowired private EventCodec codec;

    private KafkaTestSupport kafka;

    @BeforeEach
    void connect() {
        kafka = new KafkaTestSupport(broker, template, codec, Topics.ORDER_EVENTS);
    }

    @AfterEach
    void disconnect() {
        kafka.close();
    }

    private PurchaseOrder placeKeyboardOrder() {
        return service.place(new PlaceOrderRequest("alice", List.of(new LineRequest("KB-01", 2))));
    }

    private void awaitStatus(UUID id, OrderStatus expected) {
        await().atMost(Duration.ofSeconds(20)).untilAsserted(() ->
                assertThat(service.get(id).getStatus()).isEqualTo(expected));
    }

    @Test
    void placingAnOrderPublishesOrderCreatedThroughTheOutbox() throws Exception {
        mvc.perform(post("/api/orders").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"customerId\":\"alice\",\"lines\":[{\"sku\":\"kb-01\",\"quantity\":2},{\"sku\":\"MS-02\",\"quantity\":1}]}"))
                .andExpect(status().isAccepted())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.total").value(309.97));

        UUID id = service.forCustomer("alice").get(0).getId();
        OrderCreated created = kafka.await(id, OrderCreated.TYPE, OrderCreated.class);
        assertThat(created.total()).isEqualByComparingTo("309.97");
        assertThat(created.lines()).hasSize(2);
    }

    @Test
    void happyPathEndsConfirmed() throws Exception {
        PurchaseOrder order = placeKeyboardOrder();
        kafka.publish(Topics.PAYMENT_EVENTS, order.getId(), PaymentCompleted.TYPE, new PaymentCompleted(
                order.getId(), UUID.randomUUID(), "alice", order.getTotal(), List.of()));
        awaitStatus(order.getId(), OrderStatus.PAID);
        kafka.publish(Topics.INVENTORY_EVENTS, order.getId(), InventoryReserved.TYPE,
                new InventoryReserved(order.getId(), UUID.randomUUID()));
        awaitStatus(order.getId(), OrderStatus.CONFIRMED);

        mvc.perform(get("/api/orders/" + order.getId()))
                .andExpect(jsonPath("$.timeline.length()").value(3))
                .andExpect(jsonPath("$.timeline[2].status").value("CONFIRMED"));
    }

    @Test
    void failedPaymentRejectsTheOrder() throws Exception {
        PurchaseOrder order = placeKeyboardOrder();
        kafka.publish(Topics.PAYMENT_EVENTS, order.getId(), PaymentFailed.TYPE,
                new PaymentFailed(order.getId(), "Insufficient funds"));
        awaitStatus(order.getId(), OrderStatus.REJECTED);
        assertThat(service.get(order.getId()).getStatusReason()).isEqualTo("Insufficient funds");
    }

    @Test
    void outOfStockCancelsThenRefunds() throws Exception {
        PurchaseOrder order = placeKeyboardOrder();
        kafka.publish(Topics.PAYMENT_EVENTS, order.getId(), PaymentCompleted.TYPE, new PaymentCompleted(
                order.getId(), UUID.randomUUID(), "alice", order.getTotal(), List.of()));
        kafka.publish(Topics.INVENTORY_EVENTS, order.getId(), InventoryRejected.TYPE,
                new InventoryRejected(order.getId(), "Out of stock"));
        awaitStatus(order.getId(), OrderStatus.CANCELLED);
        kafka.publish(Topics.PAYMENT_EVENTS, order.getId(), PaymentRefunded.TYPE,
                new PaymentRefunded(order.getId(), UUID.randomUUID(), order.getTotal()));
        awaitStatus(order.getId(), OrderStatus.REFUNDED);
    }

    @Test
    void duplicateAndOutOfOrderEventsAreHarmless() throws Exception {
        PurchaseOrder order = placeKeyboardOrder();
        // Inventory's reply overtakes payment's: the order still confirms...
        EventEnvelope reserved = kafka.publish(Topics.INVENTORY_EVENTS, order.getId(), InventoryReserved.TYPE,
                new InventoryReserved(order.getId(), UUID.randomUUID()));
        awaitStatus(order.getId(), OrderStatus.CONFIRMED);
        // ...the late payment event can't drag it backwards, and a redelivered event is skipped.
        kafka.publish(Topics.PAYMENT_EVENTS, order.getId(), PaymentCompleted.TYPE, new PaymentCompleted(
                order.getId(), UUID.randomUUID(), "alice", order.getTotal(), List.of()));
        kafka.redeliver(Topics.INVENTORY_EVENTS, reserved);

        Thread.sleep(1_500);
        PurchaseOrder after = service.get(order.getId());
        assertThat(after.getStatus()).isEqualTo(OrderStatus.CONFIRMED);
        assertThat(after.getTimeline()).hasSize(2);
    }

    @Test
    void invalidOrdersAreRejectedUpFront() throws Exception {
        mvc.perform(post("/api/orders").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"customerId\":\"alice\",\"lines\":[{\"sku\":\"NOPE\",\"quantity\":1}]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Unknown product NOPE"));
        mvc.perform(post("/api/orders").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"customerId\":\"\",\"lines\":[]}"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/orders/" + UUID.randomUUID())).andExpect(status().isNotFound());
        assertThat(new BigDecimal("1")).isPositive();
    }
}
