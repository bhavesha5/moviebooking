package com.moviebooking.repository;

import com.moviebooking.entity.Notification;
import com.moviebooking.enums.NotificationType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface NotificationRepository extends JpaRepository<Notification, Long> {

    List<Notification> findByBookingIdAndType(Long bookingId, NotificationType type);
}
