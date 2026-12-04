package com.salman.saga.payment;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

interface AccountRepository extends JpaRepository<CustomerAccount, String> {

    /** Row lock so two concurrent orders from one customer can't both spend the same money. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from CustomerAccount a where a.customerId = :id")
    Optional<CustomerAccount> lockById(@Param("id") String id);
}

interface PaymentRepository extends JpaRepository<Payment, UUID> {
    Optional<Payment> findByOrderId(UUID orderId);

    List<Payment> findByCustomerIdOrderByCreatedAtDesc(String customerId);
}
