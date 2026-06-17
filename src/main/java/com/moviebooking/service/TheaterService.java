package com.moviebooking.service;

import com.moviebooking.entity.City;
import com.moviebooking.entity.Theater;
import com.moviebooking.exception.ResourceNotFoundException;
import com.moviebooking.repository.TheaterRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class TheaterService {

    private final TheaterRepository theaterRepository;
    private final CityService cityService;

    @Transactional
    public Theater createTheater(String name, String address, Long cityId) {
        City city = cityService.getCityById(cityId);
        Theater theater = Theater.builder()
                .name(name)
                .address(address)
                .city(city)
                .build();
        Theater saved = theaterRepository.save(theater);
        log.info("Theater created: id={}, name={}, cityId={}", saved.getId(), saved.getName(), cityId);
        return saved;
    }

    @Transactional(readOnly = true)
    public List<Theater> getTheatersByCity(Long cityId) {
        if (cityId != null) {
            return theaterRepository.findByCityIdAndActiveTrue(cityId);
        }
        return theaterRepository.findByActiveTrue();
    }

    @Transactional(readOnly = true)
    public Theater getTheaterById(Long id) {
        return theaterRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Theater not found with id: " + id));
    }

    @Transactional
    public Theater updateTheater(Long id, String name, String address) {
        Theater theater = getTheaterById(id);
        theater.setName(name);
        theater.setAddress(address);
        Theater updated = theaterRepository.save(theater);
        log.info("Theater updated: id={}", updated.getId());
        return updated;
    }

    @Transactional
    public void deleteTheater(Long id) {
        Theater theater = getTheaterById(id);
        theater.setActive(false);
        theaterRepository.save(theater);
        log.info("Theater soft-deleted: id={}", id);
    }
}
