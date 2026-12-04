package com.salman.saga.order;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

final class Dtos {

    private Dtos() {
    }

    record LineRequest(@NotBlank String sku, @Min(1) @Max(100) int quantity) {
    }

    record PlaceOrderRequest(@NotBlank @Size(max = 64) String customerId,
                             @NotEmpty @Size(max = 20) List<@Valid LineRequest> lines) {
    }

    record LineResponse(String sku, int quantity, BigDecimal unitPrice) {
    }

    record StepResponse(Instant at, OrderStatus status, String note) {
    }

    record OrderResponse(UUID id, String customerId, OrderStatus status, String statusReason, BigDecimal total,
                         List<LineResponse> lines, List<StepResponse> timeline, Instant createdAt, Instant updatedAt) {

        static OrderResponse of(PurchaseOrder o) {
            return new OrderResponse(o.getId(), o.getCustomerId(), o.getStatus(), o.getStatusReason(), o.getTotal(),
                    o.getLines().stream().map(l -> new LineResponse(l.getSku(), l.getQuantity(), l.getUnitPrice())).toList(),
                    o.getTimeline().stream().map(t -> new StepResponse(t.getAt(), t.getStatus(), t.getNote())).toList(),
                    o.getCreatedAt(), o.getUpdatedAt());
        }
    }

    record ErrorResponse(int status, String message, List<String> details) {
    }
}
