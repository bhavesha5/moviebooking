package com.moviebooking.integration;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.moviebooking.dto.request.CreateCityRequest;
import com.moviebooking.dto.request.CreateMovieRequest;
import com.moviebooking.dto.request.CreateTheaterRequest;
import com.moviebooking.entity.City;
import com.moviebooking.entity.User;
import com.moviebooking.enums.Role;
import com.moviebooking.repository.CityRepository;
import com.moviebooking.repository.MovieRepository;
import com.moviebooking.repository.TheaterRepository;
import com.moviebooking.repository.UserRepository;
import com.moviebooking.security.JwtTokenProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class AdminCrudIntegrationTest extends BaseIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private JwtTokenProvider jwtTokenProvider;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private UserRepository userRepository;
    @Autowired private CityRepository cityRepository;
    @Autowired private TheaterRepository theaterRepository;
    @Autowired private MovieRepository movieRepository;

    private String adminToken;

    @BeforeEach
    void setUp() {
        theaterRepository.deleteAll();
        movieRepository.deleteAll();
        cityRepository.deleteAll();
        userRepository.deleteAll();

        User admin = userRepository.save(User.builder()
                .name("Admin")
                .email("admin@crud.com")
                .password(passwordEncoder.encode("admin123"))
                .phone("1234567890")
                .role(Role.ADMIN)
                .build());
        adminToken = "Bearer " + jwtTokenProvider.generateToken(admin.getId(), admin.getEmail(), "ADMIN");
    }

    @Test
    void should_crudCities_successfully() throws Exception {
        CreateCityRequest request = CreateCityRequest.builder()
                .name("Mumbai")
                .state("Maharashtra")
                .build();

        // Create
        String response = mockMvc.perform(post("/api/v1/admin/cities")
                        .header("Authorization", adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Mumbai"))
                .andExpect(jsonPath("$.state").value("Maharashtra"))
                .andReturn().getResponse().getContentAsString();

        Long cityId = objectMapper.readTree(response).get("id").asLong();

        // Read
        mockMvc.perform(get("/api/v1/admin/cities/" + cityId)
                        .header("Authorization", adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Mumbai"));

        // List
        mockMvc.perform(get("/api/v1/admin/cities")
                        .header("Authorization", adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)));

        // Update
        CreateCityRequest updateRequest = CreateCityRequest.builder()
                .name("Mumbai Updated")
                .state("Maharashtra")
                .build();

        mockMvc.perform(put("/api/v1/admin/cities/" + cityId)
                        .header("Authorization", adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updateRequest)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Mumbai Updated"));

        // Delete (soft)
        mockMvc.perform(delete("/api/v1/admin/cities/" + cityId)
                        .header("Authorization", adminToken))
                .andExpect(status().isNoContent());
    }

    @Test
    void should_crudTheaters_successfully() throws Exception {
        City city = cityRepository.save(City.builder().name("Delhi").state("Delhi").build());

        CreateTheaterRequest request = CreateTheaterRequest.builder()
                .name("PVR Saket")
                .address("Select Citywalk, Saket")
                .cityId(city.getId())
                .build();

        String response = mockMvc.perform(post("/api/v1/admin/theaters")
                        .header("Authorization", adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("PVR Saket"))
                .andExpect(jsonPath("$.cityName").value("Delhi"))
                .andReturn().getResponse().getContentAsString();

        Long theaterId = objectMapper.readTree(response).get("id").asLong();

        // List by city
        mockMvc.perform(get("/api/v1/admin/theaters")
                        .header("Authorization", adminToken)
                        .param("cityId", city.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)));
    }

    @Test
    void should_crudMovies_successfully() throws Exception {
        CreateMovieRequest request = CreateMovieRequest.builder()
                .title("Inception")
                .description("A mind-bending thriller")
                .durationMinutes(148)
                .language("English")
                .genre("Sci-Fi")
                .rating("PG-13")
                .releaseDate(LocalDate.of(2010, 7, 16))
                .build();

        String response = mockMvc.perform(post("/api/v1/admin/movies")
                        .header("Authorization", adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.title").value("Inception"))
                .andExpect(jsonPath("$.durationMinutes").value(148))
                .andReturn().getResponse().getContentAsString();

        Long movieId = objectMapper.readTree(response).get("id").asLong();

        // Search
        mockMvc.perform(get("/api/v1/admin/movies/search")
                        .header("Authorization", adminToken)
                        .param("title", "Incep"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].title").value("Inception"));
    }

    @Test
    void should_return404_when_cityNotFound() throws Exception {
        mockMvc.perform(get("/api/v1/admin/cities/99999")
                        .header("Authorization", adminToken))
                .andExpect(status().isNotFound());
    }
}
