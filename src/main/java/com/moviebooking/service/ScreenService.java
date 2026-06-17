package com.moviebooking.service;

import com.moviebooking.dto.request.SeatLayoutConfig;
import com.moviebooking.entity.Screen;
import com.moviebooking.entity.Seat;
import com.moviebooking.entity.Theater;
import com.moviebooking.exception.ResourceNotFoundException;
import com.moviebooking.repository.ScreenRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class ScreenService {

    private final ScreenRepository screenRepository;
    private final TheaterService theaterService;

    @Transactional
    public Screen createScreen(String name, Integer totalRows, Integer totalColumns,
                               Long theaterId, List<SeatLayoutConfig> seatLayoutConfigs) {
        Theater theater = theaterService.getTheaterById(theaterId);

        Screen screen = Screen.builder()
                .name(name)
                .theater(theater)
                .totalRows(totalRows)
                .totalColumns(totalColumns)
                .build();

        List<Seat> seats = new ArrayList<>();
        for (SeatLayoutConfig config : seatLayoutConfigs) {
            char startRow = config.getRowStart().charAt(0);
            char endRow = config.getRowEnd().charAt(0);
            for (char row = startRow; row <= endRow; row++) {
                for (int col = 1; col <= totalColumns; col++) {
                    Seat seat = Seat.builder()
                            .screen(screen)
                            .rowLabel(String.valueOf(row))
                            .colNumber(col)
                            .seatType(config.getSeatType())
                            .build();
                    seats.add(seat);
                }
            }
        }
        screen.setSeats(seats);

        Screen saved = screenRepository.save(screen);
        log.info("Screen created: id={}, name={}, theaterId={}, seats={}",
                saved.getId(), saved.getName(), theaterId, seats.size());
        return saved;
    }

    @Transactional(readOnly = true)
    public List<Screen> getScreensByTheater(Long theaterId) {
        return screenRepository.findByTheaterIdAndActiveTrue(theaterId);
    }

    @Transactional(readOnly = true)
    public Screen getScreenById(Long id) {
        return screenRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Screen not found with id: " + id));
    }

    @Transactional
    public void deleteScreen(Long id) {
        Screen screen = getScreenById(id);
        screen.setActive(false);
        screenRepository.save(screen);
        log.info("Screen soft-deleted: id={}", id);
    }
}
