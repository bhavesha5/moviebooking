package com.moviebooking.integration;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.moviebooking.dto.request.*;
import com.moviebooking.entity.*;
import com.moviebooking.enums.*;
import com.moviebooking.repository.*;
import com.moviebooking.security.JwtTokenProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class BookingFlowIntegrationTest extends BaseIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private JwtTokenProvider jwtTokenProvider;
    @Autowired private PasswordEncoder passwordEncoder;

    @Autowired private UserRepository userRepository;
    @Autowired private CityRepository cityRepository;
    @Autowired private TheaterRepository theaterRepository;
    @Autowired private ScreenRepository screenRepository;
    @Autowired private SeatRepository seatRepository;
    @Autowired private MovieRepository movieRepository;
    @Autowired private ShowRepository showRepository;
    @Autowired private ShowSeatRepository showSeatRepository;
    @Autowired private PricingTierRepository pricingTierRepository;
    @Autowired private RefundPolicyRepository refundPolicyRepository;

    private String adminToken;
    private String customerToken;
    private Long customerId;

    @BeforeEach
    void setUp() {
        showSeatRepository.deleteAll();
        showRepository.deleteAll();
        seatRepository.deleteAll();
        screenRepository.deleteAll();
        theaterRepository.deleteAll();
        movieRepository.deleteAll();
        cityRepository.deleteAll();
        pricingTierRepository.deleteAll();
        refundPolicyRepository.deleteAll();
        userRepository.deleteAll();

        User admin = userRepository.save(User.builder()
                .name("Admin")
                .email("admin@test.com")
                .password(passwordEncoder.encode("admin123"))
                .phone("1234567890")
                .role(Role.ADMIN)
                .build());
        adminToken = "Bearer " + jwtTokenProvider.generateToken(admin.getId(), admin.getEmail(), "ADMIN");

        User customer = userRepository.save(User.builder()
                .name("Customer")
                .email("customer@test.com")
                .password(passwordEncoder.encode("cust123"))
                .phone("9876543210")
                .role(Role.CUSTOMER)
                .build());
        customerId = customer.getId();
        customerToken = "Bearer " + jwtTokenProvider.generateToken(customer.getId(), customer.getEmail(), "CUSTOMER");
    }

    @Test
    void should_completeFull_bookingFlow() throws Exception {
        City city = cityRepository.save(City.builder().name("TestCity").state("TestState").build());

        Theater theater = theaterRepository.save(Theater.builder()
                .name("TestTheater").address("123 Test St").city(city).build());

        Screen screen = screenRepository.save(Screen.builder()
                .name("Screen 1").theater(theater).totalRows(2).totalColumns(3).build());

        List<Seat> seats = seatRepository.saveAll(List.of(
                Seat.builder().screen(screen).rowLabel("A").colNumber(1).seatType(SeatType.REGULAR).build(),
                Seat.builder().screen(screen).rowLabel("A").colNumber(2).seatType(SeatType.REGULAR).build(),
                Seat.builder().screen(screen).rowLabel("A").colNumber(3).seatType(SeatType.PREMIUM).build()
        ));

        Movie movie = movieRepository.save(Movie.builder()
                .title("Test Movie").durationMinutes(120).language("English")
                .genre("Action").releaseDate(LocalDate.now().minusDays(1)).build());

        pricingTierRepository.saveAll(List.of(
                PricingTier.builder().name("Test").seatType(SeatType.REGULAR).dayType(DayType.WEEKDAY).price(new BigDecimal("200.00")).build(),
                PricingTier.builder().name("Test").seatType(SeatType.REGULAR).dayType(DayType.WEEKEND).price(new BigDecimal("250.00")).build(),
                PricingTier.builder().name("Test").seatType(SeatType.PREMIUM).dayType(DayType.WEEKDAY).price(new BigDecimal("350.00")).build(),
                PricingTier.builder().name("Test").seatType(SeatType.PREMIUM).dayType(DayType.WEEKEND).price(new BigDecimal("400.00")).build()
        ));

        refundPolicyRepository.saveAll(List.of(
                RefundPolicy.builder().name("Test").isDefault(true).hoursBeforeShowMin(24).hoursBeforeShowMax(999).refundPercentage(new BigDecimal("100.00")).build(),
                RefundPolicy.builder().name("Test").isDefault(true).hoursBeforeShowMin(0).hoursBeforeShowMax(24).refundPercentage(new BigDecimal("50.00")).build()
        ));

        Show show = showRepository.save(Show.builder()
                .movie(movie).screen(screen)
                .startTime(LocalDateTime.now().plusDays(3))
                .endTime(LocalDateTime.now().plusDays(3).plusMinutes(120))
                .pricingTierName("Test").refundPolicyName("Test").build());

        List<ShowSeat> showSeats = showSeatRepository.saveAll(seats.stream()
                .map(seat -> ShowSeat.builder()
                        .show(show).seat(seat)
                        .status(SeatStatus.AVAILABLE)
                        .price(new BigDecimal("200.00"))
                        .build())
                .toList());

        // Step 1: View seat map
        mockMvc.perform(get("/api/v1/shows/" + show.getId() + "/seats")
                        .header("Authorization", customerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.showId").value(show.getId()))
                .andExpect(jsonPath("$.seats", hasSize(3)));

        // Step 2: Hold seats
        List<Long> seatIdsToHold = List.of(showSeats.get(0).getId(), showSeats.get(1).getId());
        HoldSeatsRequest holdRequest = HoldSeatsRequest.builder()
                .seatIds(seatIdsToHold)
                .build();

        mockMvc.perform(post("/api/v1/shows/" + show.getId() + "/seats/hold")
                        .header("Authorization", customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(holdRequest)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.showId").value(show.getId()))
                .andExpect(jsonPath("$.heldSeats", hasSize(2)));

        // Step 3: Confirm booking
        BookingRequest bookingRequest = BookingRequest.builder()
                .showId(show.getId())
                .seatIds(seatIdsToHold)
                .paymentMethod("CREDIT_CARD")
                .build();

        MvcResult result = mockMvc.perform(post("/api/v1/bookings")
                        .header("Authorization", customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(bookingRequest)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.seats", hasSize(2)))
                .andExpect(jsonPath("$.payment.status").value("COMPLETED"))
                .andReturn();

        String responseBody = result.getResponse().getContentAsString();
        Long bookingId = objectMapper.readTree(responseBody).get("id").asLong();

        // Step 4: View booking history
        mockMvc.perform(get("/api/v1/bookings")
                        .header("Authorization", customerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value(bookingId));

        // Step 5: Cancel booking
        mockMvc.perform(post("/api/v1/bookings/" + bookingId + "/cancel")
                        .header("Authorization", customerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bookingId").value(bookingId))
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.refundPercentage").isNumber());
    }

    @Test
    void should_return403_when_customerAccessesAdminEndpoint() throws Exception {
        mockMvc.perform(get("/api/v1/admin/cities")
                        .header("Authorization", customerToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void should_return401_when_noToken() throws Exception {
        mockMvc.perform(get("/api/v1/cities"))
                .andExpect(status().isUnauthorized());
    }
}
