package com.salman.saga.payment;

import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.List;

/** Demo wallets: alice can afford most things, bob almost nothing, carol plenty. */
@Component
class AccountSeeder implements CommandLineRunner {

    private final AccountRepository accounts;

    AccountSeeder(AccountRepository accounts) {
        this.accounts = accounts;
    }

    @Override
    public void run(String... args) {
        if (accounts.count() > 0) {
            return;
        }
        accounts.saveAll(List.of(
                new CustomerAccount("alice", new BigDecimal("500.00")),
                new CustomerAccount("bob", new BigDecimal("40.00")),
                new CustomerAccount("carol", new BigDecimal("5000.00"))));
    }
}
