package com.salman.saga.payment;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Version;

import java.math.BigDecimal;

@Entity
public class CustomerAccount {

    @Id
    private String customerId;

    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal balance;

    @Version
    private long version;

    protected CustomerAccount() {
    }

    public CustomerAccount(String customerId, BigDecimal balance) {
        this.customerId = customerId;
        this.balance = balance;
    }

    public boolean canAfford(BigDecimal amount) {
        return balance.compareTo(amount) >= 0;
    }

    public void debit(BigDecimal amount) {
        if (!canAfford(amount)) {
            throw new IllegalStateException("Insufficient funds");
        }
        balance = balance.subtract(amount);
    }

    public void credit(BigDecimal amount) {
        balance = balance.add(amount);
    }

    public String getCustomerId() { return customerId; }
    public BigDecimal getBalance() { return balance; }
}
