package com.salman.saga.inventory;

import com.salman.saga.common.events.EventCodec;
import com.salman.saga.common.events.Topics;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
public class InventoryEventListener {

    private final InventoryService inventory;
    private final EventCodec codec;

    public InventoryEventListener(InventoryService inventory, EventCodec codec) {
        this.inventory = inventory;
        this.codec = codec;
    }

    @KafkaListener(topics = Topics.PAYMENT_EVENTS)
    public void on(String message) {
        inventory.handle(codec.readEnvelope(message));
    }
}
