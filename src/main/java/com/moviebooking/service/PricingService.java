package com.moviebooking.service;

import com.moviebooking.dto.request.PricingRuleRequest;
import com.moviebooking.entity.PricingTier;
import com.moviebooking.enums.DayType;
import com.moviebooking.enums.SeatType;
import com.moviebooking.exception.ResourceNotFoundException;
import com.moviebooking.repository.PricingTierRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class PricingService {

    private final PricingTierRepository pricingTierRepository;

    @Transactional
    public List<PricingTier> createPricingTier(String name, List<PricingRuleRequest> rules) {
        List<PricingTier> tiers = new ArrayList<>();
        for (PricingRuleRequest rule : rules) {
            PricingTier tier = PricingTier.builder()
                    .name(name)
                    .seatType(rule.getSeatType())
                    .dayType(rule.getDayType())
                    .price(rule.getPrice())
                    .build();
            tiers.add(tier);
        }
        List<PricingTier> saved = pricingTierRepository.saveAll(tiers);
        log.info("Pricing tier created: name={}, rules={}", name, saved.size());
        return saved;
    }

    @Transactional(readOnly = true)
    public List<PricingTier> getPricingTierByName(String name) {
        List<PricingTier> tiers = pricingTierRepository.findByNameAndActiveTrue(name);
        if (tiers.isEmpty()) {
            throw new ResourceNotFoundException("Pricing tier not found with name: " + name);
        }
        return tiers;
    }

    @Transactional(readOnly = true)
    public List<String> getAllPricingTierNames() {
        return pricingTierRepository.findDistinctNamesByActiveTrue();
    }

    @Transactional
    public List<PricingTier> updatePricingTier(String name, List<PricingRuleRequest> rules) {
        List<PricingTier> existing = pricingTierRepository.findByNameAndActiveTrue(name);
        if (existing.isEmpty()) {
            throw new ResourceNotFoundException("Pricing tier not found with name: " + name);
        }
        pricingTierRepository.deleteAll(existing);

        List<PricingTier> tiers = new ArrayList<>();
        for (PricingRuleRequest rule : rules) {
            PricingTier tier = PricingTier.builder()
                    .name(name)
                    .seatType(rule.getSeatType())
                    .dayType(rule.getDayType())
                    .price(rule.getPrice())
                    .build();
            tiers.add(tier);
        }
        List<PricingTier> saved = pricingTierRepository.saveAll(tiers);
        log.info("Pricing tier updated: name={}, rules={}", name, saved.size());
        return saved;
    }

    @Transactional
    public void deletePricingTier(String name) {
        List<PricingTier> tiers = pricingTierRepository.findByNameAndActiveTrue(name);
        if (tiers.isEmpty()) {
            throw new ResourceNotFoundException("Pricing tier not found with name: " + name);
        }
        tiers.forEach(tier -> tier.setActive(false));
        pricingTierRepository.saveAll(tiers);
        log.info("Pricing tier soft-deleted: name={}", name);
    }

    @Transactional(readOnly = true)
    public BigDecimal findPrice(String tierName, SeatType seatType, DayType dayType) {
        List<PricingTier> tiers = pricingTierRepository.findByNameAndActiveTrue(tierName);
        return tiers.stream()
                .filter(t -> t.getSeatType() == seatType && t.getDayType() == dayType)
                .findFirst()
                .map(PricingTier::getPrice)
                .orElseThrow(() -> new ResourceNotFoundException(
                        String.format("Price not found for tier=%s, seatType=%s, dayType=%s",
                                tierName, seatType, dayType)));
    }
}
