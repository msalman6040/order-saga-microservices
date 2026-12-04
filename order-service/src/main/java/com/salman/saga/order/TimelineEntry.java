package com.salman.saga.order;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;

import java.time.Instant;

/** One step of the order's journey through the saga, shown by the API so you can watch it unfold. */
@Embeddable
public class TimelineEntry {

    @Column(nullable = false)
    private Instant at;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private OrderStatus status;

    @Column(length = 300)
    private String note;

    protected TimelineEntry() {
    }

    public TimelineEntry(Instant at, OrderStatus status, String note) {
        this.at = at;
        this.status = status;
        this.note = note;
    }

    public Instant getAt() { return at; }
    public OrderStatus getStatus() { return status; }
    public String getNote() { return note; }
}
