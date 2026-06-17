---
name: booking-flow-debug
description: Debug the two-phase seat booking flow (Redis lock → DB pessimistic lock → payment)
---

# Booking Flow Debug Skill

## When to Use
When debugging issues in the seat holding, booking confirmation, or cancellation flow.

## Two-Phase Booking Architecture

### Phase 1: Seat Hold (Redis Soft Lock)
- **Entry point**: `BookingService.holdSeats(showId, seatIds, userId)`
- **Redis key pattern**: `lock:show:{showId}:seat:{seatId}`
- **TTL**: `booking.soft-lock-ttl-seconds` (default 600s / 10 min)
- **Operation**: `SET NX` — fails if seat already locked by another user
- **Rollback**: If any seat lock fails, release all acquired locks for this request

### Phase 2: Booking Confirmation (DB Pessimistic Lock)
- **Entry point**: `BookingService.confirmBooking(bookingRequest, userId)`
- **Steps**:
  1. Validate all seats still locked by user in Redis (`SeatLockService.isLockedByUser`)
  2. Extend Redis TTL to hard-lock duration (`booking.hard-lock-ttl-seconds`, default 900s)
  3. Acquire DB pessimistic lock: `ShowSeatRepository.findByIdInAndShowId` with `@Lock(PESSIMISTIC_WRITE)`
  4. Verify all ShowSeats are AVAILABLE in DB
  5. Set ShowSeat status → PENDING, assign booking_id
  6. Apply discount code if provided (`DiscountService.validateAndApplyDiscount`)
  7. Create Booking entity (status = CONFIRMED)
  8. Process payment (`PaymentService.processPayment`)
  9. Set ShowSeat status → BOOKED
  10. Release Redis locks
  11. Publish `BookingConfirmedEvent`
  12. Log audit entry

### Phase 3: Cancellation
- **Entry point**: `BookingService.cancelBooking(bookingId, userId)`
- **Steps**:
  1. Verify booking belongs to user and status is CONFIRMED
  2. Calculate refund via `RefundService.calculateRefund`
  3. Set ShowSeat status → AVAILABLE, clear booking_id
  4. Process refund via `PaymentService.processRefund`
  5. If discount code was used, decrement `currentUses`
  6. Set booking status → CANCELLED
  7. Publish `BookingCancelledEvent`
  8. Log audit entry

## Debug Checklist

1. **Seat lock fails**: Check Redis connectivity, verify key pattern, check if another user holds the lock
2. **Hold expired**: Redis TTL elapsed before confirmation — check `booking.soft-lock-ttl-seconds`
3. **DB lock contention**: Multiple users hitting `SELECT FOR UPDATE` — expected behavior, one wins
4. **Seat status mismatch**: Redis says available but DB says PENDING/BOOKED — stale Redis state after restart
5. **Discount code rejected**: Check validity window, max uses, min booking amount
6. **Refund calculation wrong**: Check RefundPolicy rows for the show's `refundPolicyName`, verify hours-before-show range matching

## Key Files
- `BookingService.java` — orchestrator
- `SeatLockService.java` — Redis operations
- `ShowSeatRepository.java` — pessimistic lock queries
- `PaymentService.java` — payment processing
- `DiscountService.java` — discount validation
- `RefundService.java` — refund calculation
