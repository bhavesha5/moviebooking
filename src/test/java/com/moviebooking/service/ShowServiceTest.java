package com.moviebooking.service;

import com.moviebooking.entity.Movie;
import com.moviebooking.entity.Screen;
import com.moviebooking.entity.Seat;
import com.moviebooking.entity.Show;
import com.moviebooking.entity.ShowSeat;
import com.moviebooking.enums.SeatType;
import com.moviebooking.exception.BookingNotAllowedException;
import com.moviebooking.exception.ResourceNotFoundException;
import com.moviebooking.repository.SeatRepository;
import com.moviebooking.repository.ShowRepository;
import com.moviebooking.repository.ShowSeatRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ShowServiceTest {

    @Mock
    private ShowRepository showRepository;

    @Mock
    private ShowSeatRepository showSeatRepository;

    @Mock
    private SeatRepository seatRepository;

    @Mock
    private MovieService movieService;

    @Mock
    private ScreenService screenService;

    @Mock
    private PricingService pricingService;

    @InjectMocks
    private ShowService showService;

    @Captor
    private ArgumentCaptor<Show> showCaptor;

    @Captor
    private ArgumentCaptor<List<ShowSeat>> showSeatsCaptor;

    private Movie movie;
    private Screen screen;
    private Show show;
    private LocalDateTime startTime;

    @BeforeEach
    void setUp() {
        movie = Movie.builder()
                .id(1L)
                .title("Test Movie")
                .durationMinutes(120)
                .language("English")
                .genre("Action")
                .releaseDate(LocalDate.of(2026, 1, 1))
                .build();

        screen = Screen.builder()
                .id(1L)
                .name("Screen 1")
                .totalRows(10)
                .totalColumns(15)
                .build();

        // Wednesday - weekday
        startTime = LocalDateTime.of(2026, 7, 1, 14, 0);

        show = Show.builder()
                .id(1L)
                .movie(movie)
                .screen(screen)
                .startTime(startTime)
                .endTime(startTime.plusMinutes(120))
                .pricingTierName("standard")
                .refundPolicyName("flexible")
                .active(true)
                .build();
    }

    @Test
    @DisplayName("should_createShowWithSeats_when_noOverlappingShowExists")
    void createShow_success() {
        // Arrange
        Long movieId = 1L;
        Long screenId = 1L;
        String pricingTierName = "standard";
        String refundPolicyName = "flexible";

        Seat seat1 = Seat.builder().id(1L).screen(screen).rowLabel("A").colNumber(1).seatType(SeatType.REGULAR).build();
        Seat seat2 = Seat.builder().id(2L).screen(screen).rowLabel("A").colNumber(2).seatType(SeatType.PREMIUM).build();
        List<Seat> seats = List.of(seat1, seat2);

        when(movieService.getMovieById(movieId)).thenReturn(movie);
        when(screenService.getScreenById(screenId)).thenReturn(screen);
        when(showRepository.findOverlappingShows(eq(screenId), any(LocalDateTime.class), any(LocalDateTime.class)))
                .thenReturn(Collections.emptyList());
        when(showRepository.save(any(Show.class))).thenReturn(show);
        when(seatRepository.findByScreenId(screenId)).thenReturn(seats);
        when(pricingService.findPrice(eq(pricingTierName), eq(SeatType.REGULAR), any()))
                .thenReturn(new BigDecimal("200.00"));
        when(pricingService.findPrice(eq(pricingTierName), eq(SeatType.PREMIUM), any()))
                .thenReturn(new BigDecimal("350.00"));
        when(showSeatRepository.saveAll(anyList())).thenAnswer(invocation -> invocation.getArgument(0));

        // Act
        Show result = showService.createShow(movieId, screenId, startTime, pricingTierName, refundPolicyName);

        // Assert
        assertThat(result).isNotNull();
        assertThat(result.getId()).isEqualTo(1L);
        assertThat(result.getMovie()).isEqualTo(movie);
        assertThat(result.getScreen()).isEqualTo(screen);

        verify(showRepository).save(showCaptor.capture());
        Show capturedShow = showCaptor.getValue();
        assertThat(capturedShow.getStartTime()).isEqualTo(startTime);
        assertThat(capturedShow.getEndTime()).isEqualTo(startTime.plusMinutes(120));
        assertThat(capturedShow.getPricingTierName()).isEqualTo(pricingTierName);
        assertThat(capturedShow.getRefundPolicyName()).isEqualTo(refundPolicyName);

        verify(showSeatRepository).saveAll(showSeatsCaptor.capture());
        List<ShowSeat> capturedShowSeats = showSeatsCaptor.getValue();
        assertThat(capturedShowSeats).hasSize(2);
        assertThat(capturedShowSeats.get(0).getPrice()).isEqualTo(new BigDecimal("200.00"));
        assertThat(capturedShowSeats.get(1).getPrice()).isEqualTo(new BigDecimal("350.00"));
    }

    @Test
    @DisplayName("should_throwBookingNotAllowedException_when_overlappingShowExists")
    void createShow_overlappingShow() {
        // Arrange
        Long movieId = 1L;
        Long screenId = 1L;

        when(movieService.getMovieById(movieId)).thenReturn(movie);
        when(screenService.getScreenById(screenId)).thenReturn(screen);
        when(showRepository.findOverlappingShows(eq(screenId), any(LocalDateTime.class), any(LocalDateTime.class)))
                .thenReturn(List.of(show));

        // Act & Assert
        assertThatThrownBy(() -> showService.createShow(movieId, screenId, startTime, "standard", "flexible"))
                .isInstanceOf(BookingNotAllowedException.class)
                .hasMessageContaining("overlaps with existing show");

        verify(showRepository, never()).save(any(Show.class));
        verify(showSeatRepository, never()).saveAll(anyList());
    }

    @Test
    @DisplayName("should_returnShow_when_showExistsById")
    void getShowById_success() {
        // Arrange
        when(showRepository.findById(1L)).thenReturn(Optional.of(show));

        // Act
        Show result = showService.getShowById(1L);

        // Assert
        assertThat(result).isNotNull();
        assertThat(result.getId()).isEqualTo(1L);
        assertThat(result.getMovie().getTitle()).isEqualTo("Test Movie");
        verify(showRepository).findById(1L);
    }

    @Test
    @DisplayName("should_throwResourceNotFoundException_when_showDoesNotExist")
    void getShowById_notFound() {
        // Arrange
        when(showRepository.findById(99L)).thenReturn(Optional.empty());

        // Act & Assert
        assertThatThrownBy(() -> showService.getShowById(99L))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("Show not found with id: 99");
    }

    @Test
    @DisplayName("should_returnShowsForScreenAndDate_when_showsExist")
    void getShowsByScreenAndDate() {
        // Arrange
        Long screenId = 1L;
        LocalDate date = LocalDate.of(2026, 7, 1);
        LocalDateTime dayStart = date.atStartOfDay();
        LocalDateTime dayEnd = date.plusDays(1).atStartOfDay();

        Show show2 = Show.builder()
                .id(2L)
                .movie(movie)
                .screen(screen)
                .startTime(startTime.plusHours(3))
                .endTime(startTime.plusHours(5))
                .pricingTierName("standard")
                .active(true)
                .build();

        when(showRepository.findByScreenIdAndStartTimeBetweenAndActiveTrue(screenId, dayStart, dayEnd))
                .thenReturn(List.of(show, show2));

        // Act
        List<Show> results = showService.getShowsByScreenAndDate(screenId, date);

        // Assert
        assertThat(results).hasSize(2);
        assertThat(results).extracting(Show::getId).containsExactly(1L, 2L);
        verify(showRepository).findByScreenIdAndStartTimeBetweenAndActiveTrue(screenId, dayStart, dayEnd);
    }

    @Test
    @DisplayName("should_returnDistinctMovies_when_moviesShowingInCity")
    void getMoviesShowingInCity() {
        // Arrange
        Long cityId = 1L;
        Movie movie2 = Movie.builder()
                .id(2L)
                .title("Another Movie")
                .durationMinutes(90)
                .language("English")
                .genre("Comedy")
                .releaseDate(LocalDate.of(2026, 2, 1))
                .build();

        when(showRepository.findMoviesShowingInCity(eq(cityId), any(LocalDateTime.class)))
                .thenReturn(List.of(movie, movie2));

        // Act
        List<Movie> results = showService.getMoviesShowingInCity(cityId);

        // Assert
        assertThat(results).hasSize(2);
        assertThat(results).extracting(Movie::getTitle).containsExactly("Test Movie", "Another Movie");
        verify(showRepository).findMoviesShowingInCity(eq(cityId), any(LocalDateTime.class));
    }

    @Test
    @DisplayName("should_softDeleteShow_when_showExists")
    void deleteShow_success() {
        // Arrange
        when(showRepository.findById(1L)).thenReturn(Optional.of(show));
        when(showRepository.save(any(Show.class))).thenReturn(show);

        // Act
        showService.deleteShow(1L);

        // Assert
        verify(showRepository).save(showCaptor.capture());
        Show capturedShow = showCaptor.getValue();
        assertThat(capturedShow.getActive()).isFalse();
    }
}
