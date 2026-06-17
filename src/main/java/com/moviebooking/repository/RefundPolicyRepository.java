package com.moviebooking.repository;

import com.moviebooking.entity.RefundPolicy;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface RefundPolicyRepository extends JpaRepository<RefundPolicy, Long> {

    List<RefundPolicy> findByNameAndActiveTrue(String name);

    Optional<RefundPolicy> findFirstByIsDefaultTrueAndActiveTrue();

    @Query("SELECT DISTINCT r.name FROM RefundPolicy r WHERE r.active = true")
    List<String> findDistinctNamesByActiveTrue();

    List<RefundPolicy> findByIsDefaultTrueAndActiveTrue();
}
