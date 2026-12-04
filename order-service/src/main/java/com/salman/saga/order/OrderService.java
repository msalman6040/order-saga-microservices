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
import com.salman.saga.common.inbox.InboxGuard;
import com.salman.saga.common.outbox.OutboxWriter;
import com.salman.saga.order.Dtos.LineRequest;
import com.salman.saga.order.Dtos.PlaceOrderRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class OrderService {

    private static final Logger log = LoggerFactory.getLogger(OrderService.class);

    private final PurchaseOrderRepository orders;
    private final CatalogRepository catalog;
    private final OutboxWriter outbox;
    private final InboxGuard inbox;
    private final EventCodec codec;
    private final Clock clock;

    public OrderService(PurchaseOrderRepository orders, CatalogRepository catalog, OutboxWriter outbox,
                        InboxGuard inbox, EventCodec codec, Clock clock) {
        this.orders = orders;
        this.catalog = catalog;
        this.outbox = outbox;
        this.inbox = inbox;
        this.codec = codec;
        this.clock = clock;
    }

    /**
     * Saves the order and its OrderCreated event in one transaction, then returns immediately.
     * The rest of the saga happens asynchronously; clients poll GET /api/orders/{id} to follow it.
     */
    @Transactional
    public PurchaseOrder place(PlaceOrderRequest request) {
        Map<String, Integer> merged = new LinkedHashMap<>();
        for (LineRequest line : request.lines()) {
            merged.merge(line.sku().trim().toUpperCase(), line.quantity(), Integer::sum);
        }
        List<OrderLineItem> lines = new ArrayList<>();
        for (Map.Entry<String, Integer> e : merged.entrySet()) {
            CatalogItem item = catalog.findById(e.getKey())
                    .orElseThrow(() -> new InvalidOrderException("Unknown product " + e.getKey()));
            if (e.getValue() > 100) {
                throw new InvalidOrderException("At most 100 units of " + e.getKey() + " per order");
            }
            lines.add(new OrderLineItem(item.getSku(), e.getValue(), item.getPrice()));
        }

        PurchaseOrder order = orders.save(new PurchaseOrder(UUID.randomUUID(), request.customerId().trim(), lines,
                clock.instant()));
        outbox.write(Topics.ORDER_EVENTS, order.getId(), OrderCreated.TYPE, new OrderCreated(order.getId(),
                order.getCustomerId(), lines.stream().map(OrderLineItem::toEvent).toList(), order.getTotal()));
        return order;
    }

    /** Advances the order's state machine from a payment or inventory event. Redeliveries are ignored. */
    @Transactional
    public void handle(EventEnvelope envelope) {
        if (!inbox.firstDelivery(envelope)) {
            log.info("Skipping duplicate {} {}", envelope.eventType(), envelope.eventId());
            return;
        }
        UUID orderId = UUID.fromString(envelope.orderId());
        PurchaseOrder order = orders.findById(orderId).orElse(null);
        if (order == null) {
            log.warn("{} for unknown order {}", envelope.eventType(), orderId);
            return;
        }
        Instant now = clock.instant();
        boolean moved = switch (envelope.eventType()) {
            case PaymentCompleted.TYPE -> order.moveTo(OrderStatus.PAID,
                    "Payment of $" + codec.payload(envelope, PaymentCompleted.class).amount() + " captured", now);
            case PaymentFailed.TYPE -> order.moveTo(OrderStatus.REJECTED,
                    codec.payload(envelope, PaymentFailed.class).reason(), now);
            case InventoryReserved.TYPE -> order.moveTo(OrderStatus.CONFIRMED, "Stock reserved, order confirmed", now);
            case InventoryRejected.TYPE -> order.moveTo(OrderStatus.CANCELLED,
                    codec.payload(envelope, InventoryRejected.class).reason() + "; refund in progress", now);
            case PaymentRefunded.TYPE -> order.moveTo(OrderStatus.REFUNDED,
                    "Refunded $" + codec.payload(envelope, PaymentRefunded.class).amount(), now);
            default -> false;
        };
        if (!moved) {
            log.info("Ignored {} for order {} in status {}", envelope.eventType(), orderId, order.getStatus());
        }
    }

    @Transactional(readOnly = true)
    public PurchaseOrder get(UUID id) {
        return orders.findById(id).orElseThrow(() -> new OrderNotFoundException(id));
    }

    @Transactional(readOnly = true)
    public List<PurchaseOrder> forCustomer(String customerId) {
        return orders.findByCustomerIdOrderByCreatedAtDesc(customerId);
    }

    @Transactional(readOnly = true)
    public List<CatalogItem> catalog() {
        return catalog.findAll();
    }
}
