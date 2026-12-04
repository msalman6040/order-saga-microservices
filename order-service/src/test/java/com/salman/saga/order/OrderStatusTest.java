package com.salman.saga.order;

import org.junit.jupiter.api.Test;

import static com.salman.saga.order.OrderStatus.CANCELLED;
import static com.salman.saga.order.OrderStatus.CONFIRMED;
import static com.salman.saga.order.OrderStatus.PAID;
import static com.salman.saga.order.OrderStatus.PENDING;
import static com.salman.saga.order.OrderStatus.REFUNDED;
import static com.salman.saga.order.OrderStatus.REJECTED;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OrderStatusTest {

    @Test
    void happyPathAndCompensationPathAreAllowed() {
        assertTrue(PENDING.canMoveTo(PAID));
        assertTrue(PAID.canMoveTo(CONFIRMED));
        assertTrue(PENDING.canMoveTo(REJECTED));
        assertTrue(PAID.canMoveTo(CANCELLED));
        assertTrue(CANCELLED.canMoveTo(REFUNDED));
    }

    @Test
    void eventsArrivingOutOfOrderStillReachTheRightState() {
        // InventoryReserved can overtake PaymentCompleted because they travel on different topics.
        assertTrue(PENDING.canMoveTo(CONFIRMED));
        assertTrue(PENDING.canMoveTo(CANCELLED));
        assertTrue(PENDING.canMoveTo(REFUNDED));
        // ...and the late PaymentCompleted must then be ignored.
        assertFalse(CONFIRMED.canMoveTo(PAID));
        assertFalse(REFUNDED.canMoveTo(CANCELLED));
    }

    @Test
    void finalStatesNeverChangeAndNothingGoesBackToPending() {
        for (OrderStatus from : OrderStatus.values()) {
            assertFalse(from.canMoveTo(PENDING));
        }
        for (OrderStatus to : OrderStatus.values()) {
            assertFalse(CONFIRMED.canMoveTo(to));
            assertFalse(REJECTED.canMoveTo(to));
            assertFalse(REFUNDED.canMoveTo(to));
        }
        assertFalse(PAID.canMoveTo(REJECTED));
        assertTrue(CONFIRMED.isFinal() && REJECTED.isFinal() && REFUNDED.isFinal());
        assertFalse(PAID.isFinal());
    }
}
