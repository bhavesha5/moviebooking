package com.moviebooking.controller.admin;

import com.moviebooking.dto.request.CreateScreenRequest;
import com.moviebooking.dto.response.ScreenResponse;
import com.moviebooking.entity.Screen;
import com.moviebooking.service.ScreenService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/admin")
@RequiredArgsConstructor
public class AdminScreenController {

    private final ScreenService screenService;

    @PostMapping("/theaters/{theaterId}/screens")
    public ResponseEntity<ScreenResponse> createScreen(@PathVariable Long theaterId,
                                                       @Valid @RequestBody CreateScreenRequest request) {
        Screen screen = screenService.createScreen(
                request.getName(), request.getTotalRows(), request.getTotalColumns(),
                theaterId, request.getSeatLayout());
        return ResponseEntity.status(HttpStatus.CREATED).body(toScreenResponse(screen));
    }

    @GetMapping("/theaters/{theaterId}/screens")
    public ResponseEntity<List<ScreenResponse>> getScreensByTheater(@PathVariable Long theaterId) {
        List<Screen> screens = screenService.getScreensByTheater(theaterId);
        List<ScreenResponse> response = screens.stream()
                .map(this::toScreenResponse)
                .toList();
        return ResponseEntity.ok(response);
    }

    @GetMapping("/screens/{id}")
    public ResponseEntity<ScreenResponse> getScreenById(@PathVariable Long id) {
        Screen screen = screenService.getScreenById(id);
        return ResponseEntity.ok(toScreenResponse(screen));
    }

    @DeleteMapping("/screens/{id}")
    public ResponseEntity<Void> deleteScreen(@PathVariable Long id) {
        screenService.deleteScreen(id);
        return ResponseEntity.noContent().build();
    }

    private ScreenResponse toScreenResponse(Screen screen) {
        return ScreenResponse.builder()
                .id(screen.getId())
                .name(screen.getName())
                .theaterId(screen.getTheater().getId())
                .theaterName(screen.getTheater().getName())
                .totalRows(screen.getTotalRows())
                .totalColumns(screen.getTotalColumns())
                .build();
    }
}
