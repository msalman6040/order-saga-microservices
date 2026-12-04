package com.salman.saga.order;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "purchase_order")
public class PurchaseOrder {

    @Id
    private UUID id;

    @Column(nullable = false)
    private String customerId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private OrderStatus status;

    @Column(length = 300)
    private String statusReason;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal total;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "order_line", joinColumns = @JoinColumn(name = "order_id"))
    @OrderColumn(name = "line_no")
    private List<OrderLineItem> lines = new ArrayList<>();

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "order_timeline", joinColumns = @JoinColumn(name = "order_id"))
    @OrderColumn(name = "step")
    private List<TimelineEntry> timeline = new ArrayList<>();

    @Column(nullable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant updatedAt;

    @Version
    private long version;

    protected PurchaseOrder() {
    }

    public PurchaseOrder(UUID id, String customerId, List<OrderLineItem> lines, Instant now) {
        this.id = id;
        this.customerId = customerId;
        this.lines = new ArrayList<>(lines);
        this.total = lines.stream()
                .map(l -> l.getUnitPrice().multiply(BigDecimal.valueOf(l.getQuantity())))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        this.status = OrderStatus.PENDING;
        this.createdAt = now;
        this.updatedAt = now;
        this.timeline.add(new TimelineEntry(now, OrderStatus.PENDING, "Order received, waiting for payment"));
    }

    /** Applies a saga step if the state machine allows it. Returns false for stale or impossible transitions. */
    public boolean moveTo(OrderStatus next, String note, Instant now) {
        if (!status.canMoveTo(next)) {
            return false;
        }
        status = next;
        updatedAt = now;
        if (next == OrderStatus.REJECTED || next == OrderStatus.CANCELLED) {
            statusReason = note;
        }
        timeline.add(new TimelineEntry(now, next, note));
        return true;
    }

    public UUID getId() { return id; }
    public String getCustomerId() { return customerId; }
    public OrderStatus getStatus() { return status; }
    public String getStatusReason() { return statusReason; }
    public BigDecimal getTotal() { return total; }
    public List<OrderLineItem> getLines() { return lines; }
    public List<TimelineEntry> getTimeline() { return timeline; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
