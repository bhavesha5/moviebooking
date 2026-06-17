package com.moviebooking.scheduler;

import com.moviebooking.entity.Booking;
import com.moviebooking.entity.Notification;
import com.moviebooking.enums.BookingStatus;
import com.moviebooking.enums.NotificationType;
import com.moviebooking.repository.BookingRepository;
import com.moviebooking.repository.NotificationRepository;
import com.moviebooking.service.NotificationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;

@Component
@RequiredArgsConstructor
@Slf4j
public class ReminderScheduler {

    private final BookingRepository bookingRepository;
    private final NotificationRepository notificationRepository;
    private final NotificationService notificationService;

    @Scheduled(fixedRateString = "${booking.reminder-interval-ms:1800000}")
    public void sendReminders() {
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime twoHoursFromNow = now.plusHours(2);

        List<Booking> upcomingBookings = bookingRepository.findUpcomingBookings(
                BookingStatus.CONFIRMED, now, twoHoursFromNow);

        for (Booking booking : upcomingBookings) {
            List<Notification> existingReminders = notificationRepository
                    .findByBookingIdAndType(booking.getId(), NotificationType.REMINDER);

            if (existingReminders.isEmpty()) {
                String message = String.format(
                        "Reminder: Your show '%s' starts at %s. Enjoy the movie!",
                        booking.getShow().getMovie().getTitle(),
                        booking.getShow().getStartTime()
                );

                notificationService.createNotification(
                        booking.getUser(), booking, NotificationType.REMINDER, message);

                log.info("Sent reminder for booking #{}", booking.getId());
            }
        }
    }
}
