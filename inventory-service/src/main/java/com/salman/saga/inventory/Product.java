package com.salman.saga.inventory;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Version;

@Entity
public class Product {

    @Id
    private String sku;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private int available;

    @Column(nullable = false)
    private int reserved;

    @Version
    private long version;

    protected Product() {
    }

    public Product(String sku, String name, int available) {
        this.sku = sku;
        this.name = name;
        this.available = available;
    }

    public void reserve(int quantity) {
        if (quantity > available) {
            throw new IllegalStateException("Not enough " + sku);
        }
        available -= quantity;
        reserved += quantity;
    }

    public void restock(int quantity) {
        available += quantity;
    }

    public String getSku() { return sku; }
    public String getName() { return name; }
    public int getAvailable() { return available; }
    public int getReserved() { return reserved; }
}
