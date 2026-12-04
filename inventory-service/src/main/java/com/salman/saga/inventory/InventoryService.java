package com.salman.saga.inventory;

import com.salman.saga.common.events.EventCodec;
import com.salman.saga.common.events.EventEnvelope;
import com.salman.saga.common.events.OrderLine;
import com.salman.saga.common.events.SagaEvents.InventoryRejected;
import com.salman.saga.common.events.SagaEvents.InventoryReserved;
import com.salman.saga.common.events.SagaEvents.PaymentCompleted;
import com.salman.saga.common.events.Topics;
import com.salman.saga.common.inbox.InboxGuard;
import com.salman.saga.common.outbox.OutboxWriter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class InventoryService {

    private static final Logger log = LoggerFactory.getLogger(InventoryService.class);

    private final ProductRepository products;
    private final ReservationRepository reservations;
    private final OutboxWriter outbox;
    private final InboxGuard inbox;
    private final EventCodec codec;
    private final Clock clock;

    public InventoryService(ProductRepository products, ReservationRepository reservations, OutboxWriter outbox,
                            InboxGuard inbox, EventCodec codec, Clock clock) {
        this.products = products;
        this.reservations = reservations;
        this.outbox = outbox;
        this.inbox = inbox;
        this.codec = codec;
        this.clock = clock;
    }

    @Transactional
    public void handle(EventEnvelope envelope) {
        if (!inbox.firstDelivery(envelope)) {
            log.info("Skipping duplicate {} {}", envelope.eventType(), envelope.eventId());
            return;
        }
        if (PaymentCompleted.TYPE.equals(envelope.eventType())) {
            reserve(codec.payload(envelope, PaymentCompleted.class));
        }
    }

    /** Step 3 of the saga: reserve every line or none of them (all-or-nothing within one transaction). */
    private void reserve(PaymentCompleted event) {
        if (reservations.findByOrderId(event.orderId()).isPresent()) {
            return;
        }
        Map<String, Integer> wanted = new TreeMap<>();
        for (OrderLine line : event.lines()) {
            wanted.merge(line.sku(), line.quantity(), Integer::sum);
        }
        Map<String, Product> locked = products.lockAll(wanted.keySet()).stream()
                .collect(Collectors.toMap(Product::getSku, Function.identity()));

        for (Map.Entry<String, Integer> e : wanted.entrySet()) {
            Product product = locked.get(e.getKey());
            if (product == null) {
                reject(event.orderId(), "Product " + e.getKey() + " is not stocked");
                return;
            }
            if (product.getAvailable() < e.getValue()) {
                reject(event.orderId(), "Out of stock: " + product.getName() + " (wanted " + e.getValue()
                        + ", available " + product.getAvailable() + ")");
                return;
            }
        }
        wanted.forEach((sku, qty) -> locked.get(sku).reserve(qty));
        int units = wanted.values().stream().mapToInt(Integer::intValue).sum();
        Reservation reservation = reservations.save(new Reservation(UUID.randomUUID(), event.orderId(), units,
                clock.instant()));
        outbox.write(Topics.INVENTORY_EVENTS, event.orderId(), InventoryReserved.TYPE,
                new InventoryReserved(event.orderId(), reservation.getId()));
    }

    private void reject(UUID orderId, String reason) {
        outbox.write(Topics.INVENTORY_EVENTS, orderId, InventoryRejected.TYPE, new InventoryRejected(orderId, reason));
    }

    @Transactional
    public Product restock(String sku, int quantity) {
        List<Product> locked = products.lockAll(List.of(sku));
        if (locked.isEmpty()) {
            throw new IllegalArgumentException("Unknown product " + sku);
        }
        locked.get(0).restock(quantity);
        return locked.get(0);
    }
}
