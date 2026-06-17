package com.moviebooking.repository;

import com.moviebooking.entity.ShowSeat;
import com.moviebooking.enums.SeatStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ShowSeatRepository extends JpaRepository<ShowSeat, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT ss FROM ShowSeat ss WHERE ss.id IN :ids AND ss.show.id = :showId")
    List<ShowSeat> findByIdInAndShowId(@Param("ids") List<Long> ids, @Param("showId") Long showId);

    List<ShowSeat> findByShowId(Long showId);

    List<ShowSeat> findByBookingId(Long bookingId);

    long countByShowIdAndStatus(Long showId, SeatStatus status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT ss FROM ShowSeat ss WHERE ss.show.id = :showId AND ss.seat.id IN :seatIds")
    List<ShowSeat> findByShowIdAndSeatIdInForUpdate(
            @Param("showId") Long showId,
            @Param("seatIds") List<Long> seatIds);

    @Query("SELECT ss FROM ShowSeat ss WHERE ss.show.id = :showId AND ss.seat.id IN :seatIds")
    List<ShowSeat> findByShowIdAndSeatIdIn(
            @Param("showId") Long showId,
            @Param("seatIds") List<Long> seatIds);
}
