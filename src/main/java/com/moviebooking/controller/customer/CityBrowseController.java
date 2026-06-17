package com.moviebooking.controller.customer;

import com.moviebooking.dto.response.CityResponse;
import com.moviebooking.dto.response.MovieResponse;
import com.moviebooking.dto.response.ShowResponse;
import com.moviebooking.entity.City;
import com.moviebooking.entity.Movie;
import com.moviebooking.entity.Show;
import com.moviebooking.service.CityService;
import com.moviebooking.service.ShowService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/v1/cities")
@RequiredArgsConstructor
public class CityBrowseController {

    private final CityService cityService;
    private final ShowService showService;

    @GetMapping
    public ResponseEntity<List<CityResponse>> getAllCities() {
        List<City> cities = cityService.getAllCities();
        List<CityResponse> response = cities.stream()
                .map(this::toCityResponse)
                .toList();
        return ResponseEntity.ok(response);
    }

    @GetMapping("/{cityId}/movies")
    public ResponseEntity<List<MovieResponse>> getMoviesInCity(@PathVariable Long cityId) {
        List<Movie> movies = showService.getMoviesShowingInCity(cityId);
        List<MovieResponse> response = movies.stream()
                .map(this::toMovieResponse)
                .toList();
        return ResponseEntity.ok(response);
    }

    @GetMapping("/{cityId}/movies/{movieId}/shows")
    public ResponseEntity<List<ShowResponse>> getShows(
            @PathVariable Long cityId,
            @PathVariable Long movieId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        LocalDate searchDate = (date != null) ? date : LocalDate.now();
        List<Show> shows = showService.getShowsByCityAndMovieAndDate(cityId, movieId, searchDate);
        List<ShowResponse> response = shows.stream()
                .map(this::toShowResponse)
                .toList();
        return ResponseEntity.ok(response);
    }

    private CityResponse toCityResponse(City city) {
        return CityResponse.builder()
                .id(city.getId())
                .name(city.getName())
                .state(city.getState())
                .build();
    }

    private MovieResponse toMovieResponse(Movie movie) {
        return MovieResponse.builder()
                .id(movie.getId())
                .title(movie.getTitle())
                .description(movie.getDescription())
                .durationMinutes(movie.getDurationMinutes())
                .language(movie.getLanguage())
                .genre(movie.getGenre())
                .rating(movie.getRating())
                .releaseDate(movie.getReleaseDate())
                .build();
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
