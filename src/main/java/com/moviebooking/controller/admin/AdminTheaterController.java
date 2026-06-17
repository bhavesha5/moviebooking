package com.moviebooking.controller.admin;

import com.moviebooking.dto.request.CreateTheaterRequest;
import com.moviebooking.dto.response.TheaterResponse;
import com.moviebooking.entity.Theater;
import com.moviebooking.service.TheaterService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/admin/theaters")
@RequiredArgsConstructor
public class AdminTheaterController {

    private final TheaterService theaterService;

    @PostMapping
    public ResponseEntity<TheaterResponse> createTheater(@Valid @RequestBody CreateTheaterRequest request) {
        Theater theater = theaterService.createTheater(
                request.getName(), request.getAddress(), request.getCityId());
        return ResponseEntity.status(HttpStatus.CREATED).body(toTheaterResponse(theater));
    }

    @GetMapping
    public ResponseEntity<List<TheaterResponse>> getTheaters(
            @RequestParam(required = false) Long cityId) {
        List<Theater> theaters = theaterService.getTheatersByCity(cityId);
        List<TheaterResponse> response = theaters.stream()
                .map(this::toTheaterResponse)
                .toList();
        return ResponseEntity.ok(response);
    }

    @GetMapping("/{id}")
    public ResponseEntity<TheaterResponse> getTheaterById(@PathVariable Long id) {
        Theater theater = theaterService.getTheaterById(id);
        return ResponseEntity.ok(toTheaterResponse(theater));
    }

    @PutMapping("/{id}")
    public ResponseEntity<TheaterResponse> updateTheater(@PathVariable Long id,
                                                         @Valid @RequestBody CreateTheaterRequest request) {
        Theater theater = theaterService.updateTheater(id, request.getName(), request.getAddress());
        return ResponseEntity.ok(toTheaterResponse(theater));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteTheater(@PathVariable Long id) {
        theaterService.deleteTheater(id);
        return ResponseEntity.noContent().build();
    }

    private TheaterResponse toTheaterResponse(Theater theater) {
        return TheaterResponse.builder()
                .id(theater.getId())
                .name(theater.getName())
                .address(theater.getAddress())
                .cityId(theater.getCity().getId())
                .cityName(theater.getCity().getName())
                .build();
    }
}
