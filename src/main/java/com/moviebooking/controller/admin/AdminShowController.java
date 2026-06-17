package com.moviebooking.controller.admin;

import com.moviebooking.dto.request.CreateShowRequest;
import com.moviebooking.dto.response.ShowResponse;
import com.moviebooking.entity.Show;
import com.moviebooking.service.ShowService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/v1/admin/shows")
@RequiredArgsConstructor
public class AdminShowController {

    private final ShowService showService;

    @PostMapping
    public ResponseEntity<ShowResponse> createShow(@Valid @RequestBody CreateShowRequest request) {
        Show show = showService.createShow(
                request.getMovieId(), request.getScreenId(), request.getStartTime(),
                request.getPricingTierName(), request.getRefundPolicyName());
        return ResponseEntity.status(HttpStatus.CREATED).body(toShowResponse(show));
    }

    @GetMapping
    public ResponseEntity<List<ShowResponse>> getShows(
            @RequestParam(required = false) Long screenId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        List<Show> shows = showService.getShowsByScreenAndDate(
                screenId, date != null ? date : LocalDate.now());
        List<ShowResponse> response = shows.stream()
                .map(this::toShowResponse)
                .toList();
        return ResponseEntity.ok(response);
    }

    @GetMapping("/{id}")
    public ResponseEntity<ShowResponse> getShowById(@PathVariable Long id) {
        Show show = showService.getShowById(id);
        return ResponseEntity.ok(toShowResponse(show));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> cancelShow(@PathVariable Long id) {
        showService.deleteShow(id);
        return ResponseEntity.noContent().build();
    }

    private ShowResponse toShowResponse(Show show) {
        return ShowResponse.builder()
                .id(show.getId())
                .movieTitle(show.getMovie().getTitle())
                .theaterName(show.getScreen().getTheater().getName())
                .screenName(show.getScreen().getName())
                .startTime(show.getStartTime())
                .endTime(show.getEndTime())
                .pricingTierName(show.getPricingTierName())
                .build();
    }
}
