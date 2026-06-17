package com.moviebooking.service;

import com.moviebooking.dto.response.SeatMapResponse;
import com.moviebooking.dto.response.SeatResponse;
import com.moviebooking.entity.Show;
import com.moviebooking.entity.ShowSeat;
import com.moviebooking.enums.SeatStatus;
import com.moviebooking.repository.ShowSeatRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
@Slf4j
public class SeatMapService {

    private final ShowService showService;
    private final ShowSeatRepository showSeatRepository;
    private final SeatLockService seatLockService;

    @Transactional(readOnly = true)
    public SeatMapResponse getSeatMap(Long showId) {
        Show show = showService.getShowById(showId);

        List<ShowSeat> showSeats = showSeatRepository.findByShowId(showId);
        Map<Long, String> lockedSeats = seatLockService.getLockedSeatsForShow(showId);

        List<SeatResponse> seatResponses = showSeats.stream()
                .map(showSeat -> {
                    String status;
                    if (showSeat.getStatus() == SeatStatus.BOOKED) {
                        status = "BOOKED";
                    } else if (showSeat.getStatus() == SeatStatus.PENDING) {
                        status = "HELD";
                    } else if (lockedSeats.containsKey(showSeat.getSeat().getId())) {
                        status = "HELD";
                    } else {
                        status = "AVAILABLE";
                    }

                    return SeatResponse.builder()
                            .id(showSeat.getSeat().getId())
                            .row(showSeat.getSeat().getRowLabel())
                            .col(showSeat.getSeat().getColNumber())
                            .type(showSeat.getSeat().getSeatType().name())
                            .status(status)
                            .price(showSeat.getPrice())
                            .build();
                })
                .toList();

        log.info("Seat map retrieved: showId={}, totalSeats={}", showId, seatResponses.size());

        return SeatMapResponse.builder()
                .showId(showId)
                .movieTitle(show.getMovie().getTitle())
                .theaterName(show.getScreen().getTheater().getName())
                .screenName(show.getScreen().getName())
                .startTime(show.getStartTime())
                .seats(seatResponses)
                .build();
    }
}
