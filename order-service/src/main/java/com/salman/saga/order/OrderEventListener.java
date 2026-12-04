package com.salman.saga.order;

import com.salman.saga.common.events.EventCodec;
import com.salman.saga.common.events.Topics;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
public class OrderEventListener {

    private final OrderService orders;
    private final EventCodec codec;

    public OrderEventListener(OrderService orders, EventCodec codec) {
        this.orders = orders;
        this.codec = codec;
    }

    @KafkaListener(topics = {Topics.PAYMENT_EVENTS, Topics.INVENTORY_EVENTS})
    public void on(String message) {
        orders.handle(codec.readEnvelope(message));
    }
}
