package com.moviebooking.service;

import com.moviebooking.entity.Movie;
import com.moviebooking.entity.Screen;
import com.moviebooking.entity.Seat;
import com.moviebooking.entity.Show;
import com.moviebooking.entity.ShowSeat;
import com.moviebooking.enums.DayType;
import com.moviebooking.exception.BookingNotAllowedException;
import com.moviebooking.exception.ResourceNotFoundException;
import com.moviebooking.repository.SeatRepository;
import com.moviebooking.repository.ShowRepository;
import com.moviebooking.repository.ShowSeatRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class ShowService {

    private final ShowRepository showRepository;
    private final ShowSeatRepository showSeatRepository;
    private final SeatRepository seatRepository;
    private final MovieService movieService;
    private final ScreenService screenService;
    private final PricingService pricingService;

    @Transactional
    public Show createShow(Long movieId, Long screenId, LocalDateTime startTime,
                           String pricingTierName, String refundPolicyName) {
        Movie movie = movieService.getMovieById(movieId);
        Screen screen = screenService.getScreenById(screenId);

        LocalDateTime endTime = startTime.plusMinutes(movie.getDurationMinutes());

        // Check for overlapping shows
        List<Show> overlapping = showRepository.findOverlappingShows(screenId, startTime, endTime);
        if (!overlapping.isEmpty()) {
            throw new BookingNotAllowedException(
                    "Show overlaps with existing show(s) on screen " + screenId);
        }

        Show show = Show.builder()
                .movie(movie)
                .screen(screen)
                .startTime(startTime)
                .endTime(endTime)
                .pricingTierName(pricingTierName)
                .refundPolicyName(refundPolicyName)
                .build();
        Show savedShow = showRepository.save(show);

        // Determine day type
        DayOfWeek dayOfWeek = startTime.getDayOfWeek();
        DayType dayType = (dayOfWeek == DayOfWeek.SATURDAY || dayOfWeek == DayOfWeek.SUNDAY)
                ? DayType.WEEKEND : DayType.WEEKDAY;

        // Create ShowSeat rows for every seat in the screen
        List<Seat> seats = seatRepository.findByScreenId(screenId);
        List<ShowSeat> showSeats = new ArrayList<>();
        for (Seat seat : seats) {
            BigDecimal price = pricingService.findPrice(pricingTierName, seat.getSeatType(), dayType);
            ShowSeat showSeat = ShowSeat.builder()
                    .show(savedShow)
                    .seat(seat)
                    .price(price)
                    .build();
            showSeats.add(showSeat);
        }
        showSeatRepository.saveAll(showSeats);

        log.info("Show created: id={}, movieId={}, screenId={}, startTime={}, seats={}",
                savedShow.getId(), movieId, screenId, startTime, showSeats.size());
        return savedShow;
    }

    @Transactional(readOnly = true)
    public Show getShowById(Long id) {
        return showRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Show not found with id: " + id));
    }

    @Transactional(readOnly = true)
    public List<Show> getShowsByScreenAndDate(Long screenId, LocalDate date) {
        LocalDateTime start = date.atStartOfDay();
        LocalDateTime end = date.plusDays(1).atStartOfDay();
        return showRepository.findByScreenIdAndStartTimeBetweenAndActiveTrue(screenId, start, end);
    }

    @Transactional(readOnly = true)
    public List<Show> getShowsByCityAndMovieAndDate(Long cityId, Long movieId, LocalDate date) {
        return showRepository.findShowsByCityAndMovieAndDate(cityId, movieId, date);
    }

    @Transactional(readOnly = true)
    public List<Movie> getMoviesShowingInCity(Long cityId) {
        return showRepository.findMoviesShowingInCity(cityId, LocalDateTime.now());
    }

    @Transactional
    public void deleteShow(Long id) {
        Show show = getShowById(id);
        show.setActive(false);
        showRepository.save(show);
        log.info("Show soft-deleted: id={}", id);
    }
}
