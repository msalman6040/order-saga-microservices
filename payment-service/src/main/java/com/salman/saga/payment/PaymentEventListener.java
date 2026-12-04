package com.salman.saga.payment;

import com.salman.saga.common.events.EventCodec;
import com.salman.saga.common.events.Topics;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
public class PaymentEventListener {

    private final PaymentService payments;
    private final EventCodec codec;

    public PaymentEventListener(PaymentService payments, EventCodec codec) {
        this.payments = payments;
        this.codec = codec;
    }

    @KafkaListener(topics = {Topics.ORDER_EVENTS, Topics.INVENTORY_EVENTS})
    public void on(String message) {
        payments.handle(codec.readEnvelope(message));
    }
}
