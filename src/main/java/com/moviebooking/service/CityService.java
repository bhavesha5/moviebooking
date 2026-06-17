package com.moviebooking.service;

import com.moviebooking.entity.City;
import com.moviebooking.exception.ResourceNotFoundException;
import com.moviebooking.repository.CityRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class CityService {

    private final CityRepository cityRepository;

    @Transactional
    public City createCity(String name, String state) {
        City city = City.builder()
                .name(name)
                .state(state)
                .build();
        City saved = cityRepository.save(city);
        log.info("City created: id={}, name={}", saved.getId(), saved.getName());
        return saved;
    }

    @Transactional(readOnly = true)
    public List<City> getAllCities() {
        return cityRepository.findByActiveTrue();
    }

    @Transactional(readOnly = true)
    public City getCityById(Long id) {
        return cityRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("City not found with id: " + id));
    }

    @Transactional
    public City updateCity(Long id, String name, String state) {
        City city = getCityById(id);
        city.setName(name);
        city.setState(state);
        City updated = cityRepository.save(city);
        log.info("City updated: id={}", updated.getId());
        return updated;
    }

    @Transactional
    public void deleteCity(Long id) {
        City city = getCityById(id);
        city.setActive(false);
        cityRepository.save(city);
        log.info("City soft-deleted: id={}", id);
    }
}
