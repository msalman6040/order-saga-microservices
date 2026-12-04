package com.salman.saga.common.events;

/** Each service publishes to its own topic; records are keyed by order ID so one order's events stay in order. */
public final class Topics {

    public static final String ORDER_EVENTS = "order.events";
    public static final String PAYMENT_EVENTS = "payment.events";
    public static final String INVENTORY_EVENTS = "inventory.events";

    private Topics() {
    }
}
