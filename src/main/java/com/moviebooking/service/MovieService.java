package com.moviebooking.service;

import com.moviebooking.entity.Movie;
import com.moviebooking.exception.ResourceNotFoundException;
import com.moviebooking.repository.MovieRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class MovieService {

    private final MovieRepository movieRepository;

    @Transactional
    public Movie createMovie(String title, String description, Integer durationMinutes,
                             String language, String genre, String rating, LocalDate releaseDate) {
        Movie movie = Movie.builder()
                .title(title)
                .description(description)
                .durationMinutes(durationMinutes)
                .language(language)
                .genre(genre)
                .rating(rating)
                .releaseDate(releaseDate)
                .build();
        Movie saved = movieRepository.save(movie);
        log.info("Movie created: id={}, title={}", saved.getId(), saved.getTitle());
        return saved;
    }

    @Transactional(readOnly = true)
    public List<Movie> getAllMovies() {
        return movieRepository.findByActiveTrue();
    }

    @Transactional(readOnly = true)
    public Movie getMovieById(Long id) {
        return movieRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Movie not found with id: " + id));
    }

    @Transactional(readOnly = true)
    public List<Movie> searchMoviesByTitle(String title) {
        return movieRepository.findByActiveTrueAndTitleContainingIgnoreCase(title);
    }

    @Transactional
    public Movie updateMovie(Long id, String title, String description, Integer durationMinutes,
                             String language, String genre, String rating, LocalDate releaseDate) {
        Movie movie = getMovieById(id);
        movie.setTitle(title);
        movie.setDescription(description);
        movie.setDurationMinutes(durationMinutes);
        movie.setLanguage(language);
        movie.setGenre(genre);
        movie.setRating(rating);
        movie.setReleaseDate(releaseDate);
        Movie updated = movieRepository.save(movie);
        log.info("Movie updated: id={}", updated.getId());
        return updated;
    }

    @Transactional
    public void deleteMovie(Long id) {
        Movie movie = getMovieById(id);
        movie.setActive(false);
        movieRepository.save(movie);
        log.info("Movie soft-deleted: id={}", id);
    }
}
