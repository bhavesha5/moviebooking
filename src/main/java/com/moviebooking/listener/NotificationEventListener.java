package com.moviebooking.listener;

import com.moviebooking.entity.Booking;
import com.moviebooking.enums.NotificationType;
import com.moviebooking.event.BookingCancelledEvent;
import com.moviebooking.event.BookingConfirmedEvent;
import com.moviebooking.service.NotificationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class NotificationEventListener {

    private final NotificationService notificationService;

    @Async("notificationExecutor")
    @EventListener
    public void handleBookingConfirmed(BookingConfirmedEvent event) {
        Booking booking = event.getBooking();
        log.info("Sending booking confirmation notification for booking #{}", booking.getId());

        String message = String.format(
                "Booking Confirmed! Your booking #%d for '%s' on %s is confirmed. Total: %.2f",
                booking.getId(),
                booking.getShow().getMovie().getTitle(),
                booking.getShow().getStartTime(),
                booking.getFinalAmount()
        );

        notificationService.createNotification(
                booking.getUser(), booking, NotificationType.BOOKING_CONFIRMATION, message);
    }

    @Async("notificationExecutor")
    @EventListener
    public void handleBookingCancelled(BookingCancelledEvent event) {
        Booking booking = event.getBooking();
        log.info("Sending cancellation notification for booking #{}", booking.getId());

        String message = String.format(
                "Booking Cancelled. Your booking #%d has been cancelled. Refund of %.2f will be processed.",
                booking.getId(),
                event.getRefundAmount()
        );

        notificationService.createNotification(
                booking.getUser(), booking, NotificationType.CANCELLATION, message);
    }
}
