package com.moviebooking.service;

import com.moviebooking.dto.request.RefundRuleRequest;
import com.moviebooking.entity.Booking;
import com.moviebooking.entity.RefundPolicy;
import com.moviebooking.entity.Show;
import com.moviebooking.exception.ResourceNotFoundException;
import com.moviebooking.repository.RefundPolicyRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class RefundService {

    private final RefundPolicyRepository refundPolicyRepository;

    @Transactional
    public List<RefundPolicy> createRefundPolicy(String name, boolean isDefault, List<RefundRuleRequest> rules) {
        if (isDefault) {
            List<RefundPolicy> existingDefaults = refundPolicyRepository.findByIsDefaultTrueAndActiveTrue();
            existingDefaults.forEach(p -> p.setIsDefault(false));
            refundPolicyRepository.saveAll(existingDefaults);
        }

        List<RefundPolicy> policies = new ArrayList<>();
        for (RefundRuleRequest rule : rules) {
            RefundPolicy policy = RefundPolicy.builder()
                    .name(name)
                    .isDefault(isDefault)
                    .hoursBeforeShowMin(rule.getHoursBeforeShowMin())
                    .hoursBeforeShowMax(rule.getHoursBeforeShowMax())
                    .refundPercentage(rule.getRefundPercentage())
                    .build();
            policies.add(policy);
        }
        List<RefundPolicy> saved = refundPolicyRepository.saveAll(policies);
        log.info("Refund policy created: name={}, isDefault={}, rules={}", name, isDefault, saved.size());
        return saved;
    }

    @Transactional(readOnly = true)
    public List<RefundPolicy> getRefundPolicyByName(String name) {
        List<RefundPolicy> policies = refundPolicyRepository.findByNameAndActiveTrue(name);
        if (policies.isEmpty()) {
            throw new ResourceNotFoundException("Refund policy not found with name: " + name);
        }
        return policies;
    }

    @Transactional(readOnly = true)
    public List<String> getAllRefundPolicyNames() {
        return refundPolicyRepository.findDistinctNamesByActiveTrue();
    }

    @Transactional
    public List<RefundPolicy> updateRefundPolicy(String name, boolean isDefault, List<RefundRuleRequest> rules) {
        List<RefundPolicy> existing = refundPolicyRepository.findByNameAndActiveTrue(name);
        if (existing.isEmpty()) {
            throw new ResourceNotFoundException("Refund policy not found with name: " + name);
        }
        refundPolicyRepository.deleteAll(existing);

        if (isDefault) {
            List<RefundPolicy> existingDefaults = refundPolicyRepository.findByIsDefaultTrueAndActiveTrue();
            existingDefaults.forEach(p -> p.setIsDefault(false));
            refundPolicyRepository.saveAll(existingDefaults);
        }

        List<RefundPolicy> policies = new ArrayList<>();
        for (RefundRuleRequest rule : rules) {
            RefundPolicy policy = RefundPolicy.builder()
                    .name(name)
                    .isDefault(isDefault)
                    .hoursBeforeShowMin(rule.getHoursBeforeShowMin())
                    .hoursBeforeShowMax(rule.getHoursBeforeShowMax())
                    .refundPercentage(rule.getRefundPercentage())
                    .build();
            policies.add(policy);
        }
        List<RefundPolicy> saved = refundPolicyRepository.saveAll(policies);
        log.info("Refund policy updated: name={}, isDefault={}, rules={}", name, isDefault, saved.size());
        return saved;
    }

    @Transactional
    public void deleteRefundPolicy(String name) {
        List<RefundPolicy> policies = refundPolicyRepository.findByNameAndActiveTrue(name);
        if (policies.isEmpty()) {
            throw new ResourceNotFoundException("Refund policy not found with name: " + name);
        }
        policies.forEach(p -> p.setActive(false));
        refundPolicyRepository.saveAll(policies);
        log.info("Refund policy soft-deleted: name={}", name);
    }

    @Transactional(readOnly = true)
    public BigDecimal calculateRefund(Booking booking, Show show) {
        String policyName = show.getRefundPolicyName();
        List<RefundPolicy> policies;

        if (policyName != null && !policyName.isBlank()) {
            policies = refundPolicyRepository.findByNameAndActiveTrue(policyName);
        } else {
            policies = List.of();
        }

        if (policies.isEmpty()) {
            RefundPolicy defaultPolicy = refundPolicyRepository.findFirstByIsDefaultTrueAndActiveTrue()
                    .orElseThrow(() -> new ResourceNotFoundException("No refund policy found"));
            policies = refundPolicyRepository.findByNameAndActiveTrue(defaultPolicy.getName());
        }

        long hoursUntilShow = Duration.between(LocalDateTime.now(), show.getStartTime()).toHours();

        RefundPolicy matchingRule = policies.stream()
                .filter(p -> hoursUntilShow >= p.getHoursBeforeShowMin() && hoursUntilShow < p.getHoursBeforeShowMax())
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException(
                        "No refund rule applicable for " + hoursUntilShow + " hours before show"));

        BigDecimal refundAmount = booking.getFinalAmount()
                .multiply(matchingRule.getRefundPercentage())
                .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);

        log.info("Refund calculated: bookingId={}, hoursBeforeShow={}, percentage={}, refundAmount={}",
                booking.getId(), hoursUntilShow, matchingRule.getRefundPercentage(), refundAmount);

        return refundAmount;
    }
}
