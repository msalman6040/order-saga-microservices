package com.salman.saga.order;

import com.salman.saga.order.Dtos.OrderResponse;
import com.salman.saga.order.Dtos.PlaceOrderRequest;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api")
public class OrderController {

    private final OrderService service;

    public OrderController(OrderService service) {
        this.service = service;
    }

    /** 202 Accepted: the order exists and the saga has started, but its outcome isn't known yet. */
    @PostMapping("/orders")
    public ResponseEntity<OrderResponse> place(@Valid @RequestBody PlaceOrderRequest request) {
        PurchaseOrder order = service.place(request);
        return ResponseEntity.accepted()
                .location(URI.create("/api/orders/" + order.getId()))
                .body(OrderResponse.of(order));
    }

    @GetMapping("/orders/{id}")
    public OrderResponse get(@PathVariable UUID id) {
        return OrderResponse.of(service.get(id));
    }

    @GetMapping("/orders")
    public List<OrderResponse> forCustomer(@RequestParam String customerId) {
        return service.forCustomer(customerId).stream().map(OrderResponse::of).toList();
    }

    @GetMapping("/products")
    public List<CatalogItem> products() {
        return service.catalog();
    }
}
