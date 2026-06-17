package com.moviebooking.controller.customer;

import com.moviebooking.dto.request.HoldSeatsRequest;
import com.moviebooking.dto.response.HoldResponse;
import com.moviebooking.security.CustomUserDetails;
import com.moviebooking.service.BookingService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/shows")
@RequiredArgsConstructor
public class SeatController {

    private final BookingService bookingService;

    @PostMapping("/{showId}/seats/hold")
    public ResponseEntity<HoldResponse> holdSeats(@PathVariable Long showId,
                                                  @Valid @RequestBody HoldSeatsRequest request,
                                                  @AuthenticationPrincipal CustomUserDetails userDetails) {
        HoldResponse response = bookingService.holdSeats(showId, request.getSeatIds(), userDetails.getId());
        return ResponseEntity.ok(response);
    }
}
