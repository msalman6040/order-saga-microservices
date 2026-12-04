package com.salman.saga.order;

/**
 * The order's saga state machine. Events from different topics can arrive in any order
 * (for example InventoryReserved before PaymentCompleted), so transitions are defined by what is
 * <i>still possible</i> rather than a strict sequence, and stale events can never move an order backwards.
 *
 * <pre>
 * PENDING ─► PAID ─► CONFIRMED
 *    │         └───► CANCELLED ─► REFUNDED     (out of stock: compensation)
 *    └─► REJECTED                               (payment failed)
 * </pre>
 */
public enum OrderStatus {
    PENDING, PAID, CONFIRMED, REJECTED, CANCELLED, REFUNDED;

    public boolean canMoveTo(OrderStatus next) {
        return switch (next) {
            case PENDING -> false;
            case PAID, REJECTED -> this == PENDING;
            case CONFIRMED, CANCELLED -> this == PENDING || this == PAID;
            case REFUNDED -> this == PENDING || this == PAID || this == CANCELLED;
        };
    }

    public boolean isFinal() {
        return this == CONFIRMED || this == REJECTED || this == REFUNDED;
    }
}
