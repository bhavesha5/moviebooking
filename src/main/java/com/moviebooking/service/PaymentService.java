package com.moviebooking.service;

import com.moviebooking.entity.Booking;
import com.moviebooking.entity.Payment;
import com.moviebooking.enums.PaymentStatus;
import com.moviebooking.event.PaymentCompletedEvent;
import com.moviebooking.repository.PaymentRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class PaymentService {

    private final PaymentRepository paymentRepository;
    private final ApplicationEventPublisher eventPublisher;

    @Transactional
    public Payment processPayment(Booking booking, String paymentMethod) {
        Payment payment = Payment.builder()
                .booking(booking)
                .amount(booking.getFinalAmount())
                .paymentMethod(paymentMethod)
                .status(PaymentStatus.COMPLETED)
                .transactionId(UUID.randomUUID().toString())
                .paymentTime(LocalDateTime.now())
                .build();
        Payment saved = paymentRepository.save(payment);

        log.info("Payment processed: id={}, bookingId={}, amount={}, transactionId={}",
                saved.getId(), booking.getId(), saved.getAmount(), saved.getTransactionId());

        eventPublisher.publishEvent(new PaymentCompletedEvent(this, saved));

        return saved;
    }

    @Transactional
    public Payment processRefund(Payment payment, BigDecimal refundAmount) {
        payment.setStatus(PaymentStatus.REFUNDED);
        payment.setRefundAmount(refundAmount);
        payment.setRefundTime(LocalDateTime.now());
        Payment updated = paymentRepository.save(payment);

        log.info("Refund processed: paymentId={}, refundAmount={}", payment.getId(), refundAmount);

        return updated;
    }
}
