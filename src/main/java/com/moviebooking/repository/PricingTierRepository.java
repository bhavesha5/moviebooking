package com.moviebooking.repository;

import com.moviebooking.entity.PricingTier;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface PricingTierRepository extends JpaRepository<PricingTier, Long> {

    List<PricingTier> findByNameAndActiveTrue(String name);

    @Query("SELECT DISTINCT p.name FROM PricingTier p WHERE p.active = true")
    List<String> findDistinctNamesByActiveTrue();
}
