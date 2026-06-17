package com.moviebooking.controller.admin;

import com.moviebooking.dto.request.CreateCityRequest;
import com.moviebooking.dto.response.CityResponse;
import com.moviebooking.entity.City;
import com.moviebooking.service.CityService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/admin/cities")
@RequiredArgsConstructor
public class AdminCityController {

    private final CityService cityService;

    @PostMapping
    public ResponseEntity<CityResponse> createCity(@Valid @RequestBody CreateCityRequest request) {
        City city = cityService.createCity(request.getName(), request.getState());
        return ResponseEntity.status(HttpStatus.CREATED).body(toCityResponse(city));
    }

    @GetMapping
    public ResponseEntity<List<CityResponse>> getAllCities() {
        List<City> cities = cityService.getAllCities();
        List<CityResponse> response = cities.stream()
                .map(this::toCityResponse)
                .toList();
        return ResponseEntity.ok(response);
    }

    @GetMapping("/{id}")
    public ResponseEntity<CityResponse> getCityById(@PathVariable Long id) {
        City city = cityService.getCityById(id);
        return ResponseEntity.ok(toCityResponse(city));
    }

    @PutMapping("/{id}")
    public ResponseEntity<CityResponse> updateCity(@PathVariable Long id,
                                                   @Valid @RequestBody CreateCityRequest request) {
        City city = cityService.updateCity(id, request.getName(), request.getState());
        return ResponseEntity.ok(toCityResponse(city));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteCity(@PathVariable Long id) {
        cityService.deleteCity(id);
        return ResponseEntity.noContent().build();
    }

    private CityResponse toCityResponse(City city) {
        return CityResponse.builder()
                .id(city.getId())
                .name(city.getName())
                .state(city.getState())
                .build();
    }
}
