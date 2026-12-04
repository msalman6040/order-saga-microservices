package com.salman.saga.common.events;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * The saga's event contracts. Every service depends on these records and nothing else from the others,
 * so services can be deployed and scaled independently.
 *
 * <pre>
 * OrderCreated ─► payment ─┬─► PaymentCompleted ─► inventory ─┬─► InventoryReserved ─► order CONFIRMED
 *                          │                                  └─► InventoryRejected ─► payment refunds ─► PaymentRefunded
 *                          └─► PaymentFailed ─► order REJECTED
 * </pre>
 */
public final class SagaEvents {

    private SagaEvents() {
    }

    public record OrderCreated(UUID orderId, String customerId, List<OrderLine> lines, BigDecimal total) {
        public static final String TYPE = "OrderCreated";
    }

    public record PaymentCompleted(UUID orderId, UUID paymentId, String customerId, BigDecimal amount,
                                   List<OrderLine> lines) {
        public static final String TYPE = "PaymentCompleted";
    }

    public record PaymentFailed(UUID orderId, String reason) {
        public static final String TYPE = "PaymentFailed";
    }

    public record InventoryReserved(UUID orderId, UUID reservationId) {
        public static final String TYPE = "InventoryReserved";
    }

    public record InventoryRejected(UUID orderId, String reason) {
        public static final String TYPE = "InventoryRejected";
    }

    public record PaymentRefunded(UUID orderId, UUID paymentId, BigDecimal amount) {
        public static final String TYPE = "PaymentRefunded";
    }
}
