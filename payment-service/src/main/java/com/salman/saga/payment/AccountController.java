package com.salman.saga.payment;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.List;

@RestController
@RequestMapping("/api/accounts")
public class AccountController {

    record DepositRequest(@NotNull @DecimalMin("0.01") @DecimalMax("10000.00") @Digits(integer = 5, fraction = 2)
                          BigDecimal amount) {
    }

    record AccountResponse(String customerId, BigDecimal balance, List<Payment> payments) {
    }

    private final AccountRepository accounts;
    private final PaymentRepository payments;
    private final PaymentService service;

    public AccountController(AccountRepository accounts, PaymentRepository payments, PaymentService service) {
        this.accounts = accounts;
        this.payments = payments;
        this.service = service;
    }

    @GetMapping
    public List<CustomerAccount> all() {
        return accounts.findAll();
    }

    @GetMapping("/{customerId}")
    public ResponseEntity<AccountResponse> one(@PathVariable String customerId) {
        return accounts.findById(customerId)
                .map(a -> ResponseEntity.ok(new AccountResponse(a.getCustomerId(), a.getBalance(),
                        payments.findByCustomerIdOrderByCreatedAtDesc(customerId))))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @PostMapping("/{customerId}/deposit")
    public CustomerAccount deposit(@PathVariable String customerId, @Valid @RequestBody DepositRequest request) {
        return service.deposit(customerId, request.amount());
    }
}
