package com.moviebooking.service;

import com.moviebooking.entity.Booking;
import com.moviebooking.entity.Notification;
import com.moviebooking.entity.User;
import com.moviebooking.enums.NotificationChannel;
import com.moviebooking.enums.NotificationStatus;
import com.moviebooking.enums.NotificationType;
import com.moviebooking.repository.NotificationRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
@Slf4j
public class NotificationService {

    private final NotificationRepository notificationRepository;

    @Transactional
    public Notification createNotification(User user, Booking booking, NotificationType type, String message) {
        Notification notification = Notification.builder()
                .user(user)
                .booking(booking)
                .type(type)
                .channel(NotificationChannel.EMAIL)
                .status(NotificationStatus.SENT)
                .message(message)
                .sentAt(LocalDateTime.now())
                .build();
        Notification saved = notificationRepository.save(notification);
        log.info("Notification sent: id={}, type={}, userId={}, bookingId={}",
                saved.getId(), type, user.getId(), booking.getId());
        return saved;
    }
}
