package com.moviebooking.repository;

import com.moviebooking.entity.Booking;
import com.moviebooking.enums.BookingStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface BookingRepository extends JpaRepository<Booking, Long> {

    List<Booking> findByUserIdOrderByBookingTimeDesc(Long userId);

    List<Booking> findByShowId(Long showId);

    @Query("SELECT b FROM Booking b JOIN FETCH b.show s JOIN FETCH s.movie JOIN FETCH b.user " +
            "WHERE b.status = :status AND s.startTime BETWEEN :from AND :to")
    List<Booking> findUpcomingBookings(@Param("status") BookingStatus status,
                                       @Param("from") LocalDateTime from,
                                       @Param("to") LocalDateTime to);
}
