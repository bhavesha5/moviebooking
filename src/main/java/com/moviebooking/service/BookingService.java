package com.moviebooking.service;

import com.moviebooking.dto.response.*;
import com.moviebooking.entity.*;
import com.moviebooking.enums.AuditAction;
import com.moviebooking.enums.BookingStatus;
import com.moviebooking.enums.SeatStatus;
import com.moviebooking.event.BookingCancelledEvent;
import com.moviebooking.event.BookingConfirmedEvent;
import com.moviebooking.exception.*;
import com.moviebooking.repository.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class BookingService {

    private final ShowService showService;
    private final SeatLockService seatLockService;
    private final DiscountService discountService;
    private final PaymentService paymentService;
    private final RefundService refundService;
    private final AuditLogService auditLogService;
    private final ShowSeatRepository showSeatRepository;
    private final BookingRepository bookingRepository;
    private final PaymentRepository paymentRepository;
    private final UserRepository userRepository;
    private final ApplicationEventPublisher eventPublisher;

    @Transactional(readOnly = true)
    public HoldResponse holdSeats(Long showId, List<Long> seatIds, Long userId) {
        // Validate show exists, is active, and is in the future
        Show show = showService.getShowById(showId);
        if (!show.getActive()) {
            throw new BookingNotAllowedException("Show is no longer active");
        }
        if (show.getStartTime().isBefore(LocalDateTime.now())) {
            throw new BookingNotAllowedException("Cannot hold seats for a show that has already started");
        }

        // Check DB: all seatIds must have status AVAILABLE for this show
        List<ShowSeat> showSeats = showSeatRepository.findByShowIdAndSeatIdIn(showId, seatIds);
        if (showSeats.size() != seatIds.size()) {
            throw new SeatUnavailableException("One or more seats not found for this show");
        }
        for (ShowSeat showSeat : showSeats) {
            if (showSeat.getStatus() != SeatStatus.AVAILABLE) {
                throw new SeatUnavailableException(
                        "Seat " + showSeat.getSeat().getRowLabel() + showSeat.getSeat().getColNumber()
                                + " is not available");
            }
        }

        // Check Redis: none of these seats are locked by another user
        for (Long seatId : seatIds) {
            if (seatLockService.isLocked(showId, seatId)
                    && !seatLockService.isLockedByUser(showId, seatId, userId)) {
                throw new SeatUnavailableException("Seat " + seatId + " is currently held by another user");
            }
        }

        // Release any previous locks this user had for this show
        seatLockService.releaseUserLocksForShow(showId, userId, seatIds);

        // Lock each seat in Redis; rollback on failure
        List<Long> lockedSeatIds = new ArrayList<>();
        try {
            for (Long seatId : seatIds) {
                boolean locked = seatLockService.lockSeat(showId, seatId, userId);
                if (!locked) {
                    // Could be locked by another user between our check and lock attempt
                    if (!seatLockService.isLockedByUser(showId, seatId, userId)) {
                        throw new SeatUnavailableException(
                                "Failed to acquire lock for seat " + seatId);
                    }
                }
                lockedSeatIds.add(seatId);
            }
        } catch (SeatUnavailableException e) {
            // Rollback locks already acquired
            for (Long lockedSeatId : lockedSeatIds) {
                seatLockService.releaseLock(showId, lockedSeatId);
            }
            throw e;
        }

        log.info("Seats held: showId={}, seatIds={}, userId={}", showId, seatIds, userId);

        return HoldResponse.builder()
                .showId(showId)
                .heldSeats(seatIds)
                .holdExpiresInSeconds(seatLockService.getSoftLockTtlSeconds())
                .message("Seats held successfully")
                .build();
    }

    @Transactional
    public BookingResponse confirmBooking(Long showId, List<Long> seatIds, String discountCode,
                                          String paymentMethod, Long userId) {
        // Validate Redis locks exist and belong to this user
        for (Long seatId : seatIds) {
            if (!seatLockService.isLockedByUser(showId, seatId, userId)) {
                throw new HoldExpiredException(
                        "Hold expired for seat " + seatId + ". Please select seats again.");
            }
        }

        // Extend Redis TTL for all seats
        for (Long seatId : seatIds) {
            seatLockService.extendLock(showId, seatId, userId);
        }

        // SELECT FOR UPDATE on ShowSeat rows (pessimistic lock)
        List<ShowSeat> showSeats = showSeatRepository.findByShowIdAndSeatIdInForUpdate(showId, seatIds);
        if (showSeats.size() != seatIds.size()) {
            throw new SeatUnavailableException("One or more seats not found for this show");
        }

        // Validate all seats are AVAILABLE in DB
        for (ShowSeat showSeat : showSeats) {
            if (showSeat.getStatus() != SeatStatus.AVAILABLE) {
                throw new SeatUnavailableException(
                        "Seat " + showSeat.getSeat().getRowLabel() + showSeat.getSeat().getColNumber()
                                + " is no longer available");
            }
        }

        // Set ShowSeat status = PENDING
        showSeats.forEach(ss -> ss.setStatus(SeatStatus.PENDING));
        showSeatRepository.saveAll(showSeats);

        // Calculate total price
        BigDecimal totalAmount = showSeats.stream()
                .map(ShowSeat::getPrice)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        // Apply discount if provided
        BigDecimal discountAmount = BigDecimal.ZERO;
        DiscountCode appliedDiscountCode = null;
        if (discountCode != null && !discountCode.isBlank()) {
            DiscountService.DiscountResult discountResult =
                    discountService.validateAndApplyDiscount(discountCode, totalAmount);
            discountAmount = discountResult.discountAmount();
            appliedDiscountCode = discountResult.discountCode();
        }

        BigDecimal finalAmount = totalAmount.subtract(discountAmount);

        // Load user
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + userId));

        // Create Booking entity
        Show show = showService.getShowById(showId);
        Booking booking = Booking.builder()
                .user(user)
                .show(show)
                .status(BookingStatus.CONFIRMED)
                .totalAmount(totalAmount)
                .discountAmount(discountAmount)
                .finalAmount(finalAmount)
                .discountCode(appliedDiscountCode)
                .bookingTime(LocalDateTime.now())
                .build();
        booking = bookingRepository.save(booking);

        // Process payment
        Payment payment = paymentService.processPayment(booking, paymentMethod);

        // Update ShowSeat status = BOOKED, set booking_id
        for (ShowSeat showSeat : showSeats) {
            showSeat.setStatus(SeatStatus.BOOKED);
            showSeat.setBooking(booking);
        }
        showSeatRepository.saveAll(showSeats);

        // Delete Redis locks
        seatLockService.releaseAllLocksForShow(showId, seatIds);

        // Publish event
        eventPublisher.publishEvent(new BookingConfirmedEvent(this, booking));

        // Audit log
        auditLogService.log(userId, AuditAction.BOOKING_CREATED, "Booking", booking.getId(),
                "Booking confirmed for show " + showId + " with " + seatIds.size() + " seats");

        log.info("Booking confirmed: bookingId={}, showId={}, userId={}, finalAmount={}",
                booking.getId(), showId, userId, finalAmount);

        return buildBookingResponse(booking);
    }

    @Transactional
    public CancellationResponse cancelBooking(Long bookingId, Long userId) {
        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found with id: " + bookingId));

        // Validate belongs to user
        if (!booking.getUser().getId().equals(userId)) {
            throw new BookingNotAllowedException("Booking does not belong to this user");
        }

        // Validate status is CONFIRMED
        if (booking.getStatus() != BookingStatus.CONFIRMED) {
            throw new BookingNotAllowedException("Booking is not in CONFIRMED status");
        }

        // Validate show hasn't started
        Show show = booking.getShow();
        if (show.getStartTime().isBefore(LocalDateTime.now())) {
            throw new BookingNotAllowedException("Cannot cancel booking for a show that has already started");
        }

        // Calculate refund
        BigDecimal refundAmount = refundService.calculateRefund(booking, show);

        // Update booking status
        booking.setStatus(BookingStatus.CANCELLED);
        booking.setCancellationTime(LocalDateTime.now());
        bookingRepository.save(booking);

        // Release ShowSeat rows
        List<ShowSeat> showSeats = showSeatRepository.findByBookingId(bookingId);
        for (ShowSeat showSeat : showSeats) {
            showSeat.setStatus(SeatStatus.AVAILABLE);
            showSeat.setBooking(null);
        }
        showSeatRepository.saveAll(showSeats);

        // Process refund via payment
        Payment payment = paymentRepository.findByBookingId(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("Payment not found for booking: " + bookingId));
        paymentService.processRefund(payment, refundAmount);

        // If discount code was used, decrement currentUses
        if (booking.getDiscountCode() != null) {
            DiscountCode dc = booking.getDiscountCode();
            dc.setCurrentUses(Math.max(0, dc.getCurrentUses() - 1));
        }

        // Publish event
        eventPublisher.publishEvent(new BookingCancelledEvent(this, booking, refundAmount));

        // Audit log
        auditLogService.log(userId, AuditAction.BOOKING_CANCELLED, "Booking", bookingId,
                "Booking cancelled, refund amount: " + refundAmount);

        log.info("Booking cancelled: bookingId={}, userId={}, refundAmount={}",
                bookingId, userId, refundAmount);

        // Calculate refund percentage
        BigDecimal refundPercentage = BigDecimal.ZERO;
        if (booking.getFinalAmount().compareTo(BigDecimal.ZERO) > 0) {
            refundPercentage = refundAmount.multiply(BigDecimal.valueOf(100))
                    .divide(booking.getFinalAmount(), 2, java.math.RoundingMode.HALF_UP);
        }

        return CancellationResponse.builder()
                .bookingId(bookingId)
                .status(BookingStatus.CANCELLED.name())
                .refundAmount(refundAmount)
                .refundPercentage(refundPercentage)
                .reason("Cancelled by user")
                .cancellationTime(booking.getCancellationTime())
                .build();
    }

    @Transactional(readOnly = true)
    public List<BookingResponse> getBookingHistory(Long userId) {
        List<Booking> bookings = bookingRepository.findByUserIdOrderByBookingTimeDesc(userId);
        return bookings.stream()
                .map(this::buildBookingResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public BookingResponse getBookingById(Long bookingId, Long userId) {
        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found with id: " + bookingId));
        if (!booking.getUser().getId().equals(userId)) {
            throw new BookingNotAllowedException("Booking does not belong to this user");
        }
        return buildBookingResponse(booking);
    }

    private BookingResponse buildBookingResponse(Booking booking) {
        Show show = booking.getShow();

        ShowResponse showResponse = ShowResponse.builder()
                .id(show.getId())
                .movieTitle(show.getMovie().getTitle())
                .theaterName(show.getScreen().getTheater().getName())
                .screenName(show.getScreen().getName())
                .startTime(show.getStartTime())
                .endTime(show.getEndTime())
                .pricingTierName(show.getPricingTierName())
                .build();

        List<ShowSeat> showSeats = showSeatRepository.findByBookingId(booking.getId());
        List<SeatResponse> seatResponses = showSeats.stream()
                .map(ss -> SeatResponse.builder()
                        .id(ss.getSeat().getId())
                        .row(ss.getSeat().getRowLabel())
                        .col(ss.getSeat().getColNumber())
                        .type(ss.getSeat().getSeatType().name())
                        .status(ss.getStatus().name())
                        .price(ss.getPrice())
                        .build())
                .toList();

        PaymentResponse paymentResponse = null;
        Payment payment = paymentRepository.findByBookingId(booking.getId()).orElse(null);
        if (payment != null) {
            paymentResponse = PaymentResponse.builder()
                    .transactionId(payment.getTransactionId())
                    .method(payment.getPaymentMethod())
                    .status(payment.getStatus().name())
                    .amount(payment.getAmount())
                    .build();
        }

        return BookingResponse.builder()
                .id(booking.getId())
                .status(booking.getStatus().name())
                .show(showResponse)
                .seats(seatResponses)
                .totalAmount(booking.getTotalAmount())
                .discountCode(booking.getDiscountCode() != null
                        ? booking.getDiscountCode().getCode() : null)
                .discountAmount(booking.getDiscountAmount())
                .finalAmount(booking.getFinalAmount())
                .payment(paymentResponse)
                .bookingTime(booking.getBookingTime())
                .build();
    }
}
