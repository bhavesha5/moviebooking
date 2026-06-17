package com.moviebooking.controller.admin;

import com.moviebooking.dto.request.CreatePricingTierRequest;
import com.moviebooking.dto.response.PricingRuleResponse;
import com.moviebooking.dto.response.PricingTierResponse;
import com.moviebooking.entity.PricingTier;
import com.moviebooking.service.PricingService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/v1/admin/pricing-tiers")
@RequiredArgsConstructor
public class AdminPricingTierController {

    private final PricingService pricingService;

    @PostMapping
    public ResponseEntity<PricingTierResponse> createPricingTier(
            @Valid @RequestBody CreatePricingTierRequest request) {
        List<PricingTier> tiers = pricingService.createPricingTier(
                request.getName(), request.getPricingRules());
        return ResponseEntity.status(HttpStatus.CREATED).body(toPricingTierResponse(tiers));
    }

    @GetMapping
    public ResponseEntity<List<String>> getAllTierNames() {
        List<String> names = pricingService.getAllPricingTierNames();
        return ResponseEntity.ok(names);
    }

    @GetMapping("/{name}")
    public ResponseEntity<PricingTierResponse> getTierByName(@PathVariable String name) {
        List<PricingTier> tiers = pricingService.getPricingTierByName(name);
        return ResponseEntity.ok(toPricingTierResponse(tiers));
    }

    @PutMapping("/{name}")
    public ResponseEntity<PricingTierResponse> updateTier(@PathVariable String name,
                                                          @Valid @RequestBody CreatePricingTierRequest request) {
        List<PricingTier> tiers = pricingService.updatePricingTier(name, request.getPricingRules());
        return ResponseEntity.ok(toPricingTierResponse(tiers));
    }

    @DeleteMapping("/{name}")
    public ResponseEntity<Void> deleteTier(@PathVariable String name) {
        pricingService.deletePricingTier(name);
        return ResponseEntity.noContent().build();
    }

    private PricingTierResponse toPricingTierResponse(List<PricingTier> tiers) {
        if (tiers.isEmpty()) {
            return PricingTierResponse.builder().build();
        }
        String tierName = tiers.get(0).getName();
        List<PricingRuleResponse> rules = tiers.stream()
                .map(t -> PricingRuleResponse.builder()
                        .seatType(t.getSeatType().name())
                        .dayType(t.getDayType().name())
                        .price(t.getPrice())
                        .build())
                .collect(Collectors.toList());
        return PricingTierResponse.builder()
                .name(tierName)
                .rules(rules)
                .build();
    }
}
