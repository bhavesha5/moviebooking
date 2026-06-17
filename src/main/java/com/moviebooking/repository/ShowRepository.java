package com.moviebooking.repository;

import com.moviebooking.entity.Movie;
import com.moviebooking.entity.Show;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface ShowRepository extends JpaRepository<Show, Long> {

    List<Show> findByScreenIdAndStartTimeBetweenAndActiveTrue(Long screenId, LocalDateTime start, LocalDateTime end);

    @Query("SELECT s FROM Show s JOIN s.screen sc JOIN sc.theater t WHERE t.city.id = :cityId AND s.movie.id = :movieId AND s.active = true AND CAST(s.startTime AS date) = :date ORDER BY s.startTime")
    List<Show> findShowsByCityAndMovieAndDate(@Param("cityId") Long cityId, @Param("movieId") Long movieId, @Param("date") LocalDate date);

    @Query("SELECT DISTINCT s.movie FROM Show s JOIN s.screen sc JOIN sc.theater t WHERE t.city.id = :cityId AND s.active = true AND s.startTime > :now")
    List<Movie> findMoviesShowingInCity(@Param("cityId") Long cityId, @Param("now") LocalDateTime now);

    @Query("SELECT s FROM Show s WHERE s.screen.id = :screenId AND s.active = true AND s.startTime < :endTime AND s.endTime > :startTime")
    List<Show> findOverlappingShows(
            @Param("screenId") Long screenId,
            @Param("startTime") LocalDateTime startTime,
            @Param("endTime") LocalDateTime endTime);
}
