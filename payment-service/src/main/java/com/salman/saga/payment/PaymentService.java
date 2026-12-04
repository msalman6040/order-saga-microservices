package com.salman.saga.payment;

import com.salman.saga.common.events.EventCodec;
import com.salman.saga.common.events.EventEnvelope;
import com.salman.saga.common.events.SagaEvents.InventoryRejected;
import com.salman.saga.common.events.SagaEvents.OrderCreated;
import com.salman.saga.common.events.SagaEvents.PaymentCompleted;
import com.salman.saga.common.events.SagaEvents.PaymentFailed;
import com.salman.saga.common.events.SagaEvents.PaymentRefunded;
import com.salman.saga.common.events.Topics;
import com.salman.saga.common.inbox.InboxGuard;
import com.salman.saga.common.outbox.OutboxWriter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.util.Optional;
import java.util.UUID;

@Service
public class PaymentService {

    private static final Logger log = LoggerFactory.getLogger(PaymentService.class);

    private final AccountRepository accounts;
    private final PaymentRepository payments;
    private final OutboxWriter outbox;
    private final InboxGuard inbox;
    private final EventCodec codec;
    private final Clock clock;

    public PaymentService(AccountRepository accounts, PaymentRepository payments, OutboxWriter outbox,
                          InboxGuard inbox, EventCodec codec, Clock clock) {
        this.accounts = accounts;
        this.payments = payments;
        this.outbox = outbox;
        this.inbox = inbox;
        this.codec = codec;
        this.clock = clock;
    }

    @Transactional
    public void handle(EventEnvelope envelope) {
        if (!inbox.firstDelivery(envelope)) {
            log.info("Skipping duplicate {} {}", envelope.eventType(), envelope.eventId());
            return;
        }
        switch (envelope.eventType()) {
            case OrderCreated.TYPE -> charge(codec.payload(envelope, OrderCreated.class));
            case InventoryRejected.TYPE -> refund(codec.payload(envelope, InventoryRejected.class));
            default -> log.debug("Payment service ignores {}", envelope.eventType());
        }
    }

    /** Step 2 of the saga: take the money, or fail the order. */
    private void charge(OrderCreated event) {
        if (payments.findByOrderId(event.orderId()).isPresent()) {
            return;
        }
        Optional<CustomerAccount> account = accounts.lockById(event.customerId());
        if (account.isEmpty()) {
            fail(event.orderId(), "No wallet for customer " + event.customerId());
            return;
        }
        if (event.total().signum() <= 0) {
            fail(event.orderId(), "Order total must be positive");
            return;
        }
        if (!account.get().canAfford(event.total())) {
            fail(event.orderId(), "Insufficient funds: balance $" + account.get().getBalance()
                    + ", order total $" + event.total());
            return;
        }
        account.get().debit(event.total());
        Payment payment = payments.save(new Payment(UUID.randomUUID(), event.orderId(), event.customerId(),
                event.total(), clock.instant()));
        outbox.write(Topics.PAYMENT_EVENTS, event.orderId(), PaymentCompleted.TYPE, new PaymentCompleted(
                event.orderId(), payment.getId(), event.customerId(), event.total(), event.lines()));
    }

    /** Compensating transaction: inventory couldn't fulfil a paid order, so give the money back. */
    private void refund(InventoryRejected event) {
        Optional<Payment> payment = payments.findByOrderId(event.orderId())
                .filter(p -> p.getStatus() == Payment.Status.CHARGED);
        if (payment.isEmpty()) {
            return;
        }
        Payment p = payment.get();
        CustomerAccount account = accounts.lockById(p.getCustomerId())
                .orElseThrow(() -> new IllegalStateException("Wallet disappeared for " + p.getCustomerId()));
        account.credit(p.getAmount());
        p.markRefunded(clock.instant());
        outbox.write(Topics.PAYMENT_EVENTS, event.orderId(), PaymentRefunded.TYPE,
                new PaymentRefunded(event.orderId(), p.getId(), p.getAmount()));
    }

    private void fail(UUID orderId, String reason) {
        outbox.write(Topics.PAYMENT_EVENTS, orderId, PaymentFailed.TYPE, new PaymentFailed(orderId, reason));
    }

    @Transactional
    public CustomerAccount deposit(String customerId, BigDecimal amount) {
        CustomerAccount account = accounts.lockById(customerId)
                .orElseGet(() -> accounts.save(new CustomerAccount(customerId, BigDecimal.ZERO)));
        account.credit(amount);
        return account;
    }
}
