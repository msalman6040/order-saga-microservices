package com.salman.saga.inventory;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/inventory")
public class InventoryController {

    record RestockRequest(@Min(1) @Max(10_000) int quantity) {
    }

    private final ProductRepository products;
    private final InventoryService service;

    public InventoryController(ProductRepository products, InventoryService service) {
        this.products = products;
        this.service = service;
    }

    @GetMapping
    public List<Product> all() {
        return products.findAll();
    }

    @PostMapping("/{sku}/restock")
    public Product restock(@PathVariable String sku, @Valid @RequestBody RestockRequest request) {
        return service.restock(sku, request.quantity());
    }

    @ExceptionHandler(IllegalArgumentException.class)
    ResponseEntity<Map<String, String>> notFound(IllegalArgumentException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("message", ex.getMessage()));
    }
}
