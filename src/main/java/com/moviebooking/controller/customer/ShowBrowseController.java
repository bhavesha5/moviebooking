package com.moviebooking.controller.customer;

import com.moviebooking.dto.response.SeatMapResponse;
import com.moviebooking.service.SeatMapService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/shows")
@RequiredArgsConstructor
public class ShowBrowseController {

    private final SeatMapService seatMapService;

    @GetMapping("/{showId}/seats")
    public ResponseEntity<SeatMapResponse> getSeatMap(@PathVariable Long showId) {
        SeatMapResponse seatMap = seatMapService.getSeatMap(showId);
        return ResponseEntity.ok(seatMap);
    }
}
