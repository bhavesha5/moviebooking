package com.moviebooking.service;

import com.moviebooking.dto.request.CreateDiscountCodeRequest;
import com.moviebooking.entity.DiscountCode;
import com.moviebooking.enums.DiscountType;
import com.moviebooking.exception.InvalidDiscountCodeException;
import com.moviebooking.exception.ResourceNotFoundException;
import com.moviebooking.repository.DiscountCodeRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class DiscountService {

    private final DiscountCodeRepository discountCodeRepository;

    public record DiscountResult(BigDecimal discountAmount, DiscountCode discountCode) {}

    @Transactional
    public DiscountCode createDiscountCode(CreateDiscountCodeRequest request) {
        DiscountCode discountCode = DiscountCode.builder()
                .code(request.getCode().toUpperCase())
                .discountType(request.getDiscountType())
                .discountValue(request.getDiscountValue())
                .maxUses(request.getMaxUses())
                .validFrom(request.getValidFrom())
                .validUntil(request.getValidUntil())
                .minBookingAmount(request.getMinBookingAmount())
                .maxDiscountAmount(request.getMaxDiscountAmount())
                .build();
        DiscountCode saved = discountCodeRepository.save(discountCode);
        log.info("Discount code created: id={}, code={}", saved.getId(), saved.getCode());
        return saved;
    }

    @Transactional(readOnly = true)
    public DiscountCode getByCode(String code) {
        return discountCodeRepository.findByCodeAndActiveTrue(code.toUpperCase())
                .orElseThrow(() -> new ResourceNotFoundException("Discount code not found: " + code));
    }

    @Transactional(readOnly = true)
    public List<DiscountCode> getAllDiscountCodes() {
        return discountCodeRepository.findByActiveTrue();
    }

    @Transactional
    public DiscountCode updateDiscountCode(String code, CreateDiscountCodeRequest request) {
        DiscountCode discountCode = getByCode(code);
        discountCode.setDiscountType(request.getDiscountType());
        discountCode.setDiscountValue(request.getDiscountValue());
        discountCode.setMaxUses(request.getMaxUses());
        discountCode.setValidFrom(request.getValidFrom());
        discountCode.setValidUntil(request.getValidUntil());
        discountCode.setMinBookingAmount(request.getMinBookingAmount());
        discountCode.setMaxDiscountAmount(request.getMaxDiscountAmount());
        DiscountCode updated = discountCodeRepository.save(discountCode);
        log.info("Discount code updated: id={}, code={}", updated.getId(), updated.getCode());
        return updated;
    }

    @Transactional
    public void deactivateDiscountCode(String code) {
        DiscountCode discountCode = getByCode(code);
        discountCode.setActive(false);
        discountCodeRepository.save(discountCode);
        log.info("Discount code deactivated: code={}", code);
    }

    @Transactional
    public DiscountResult validateAndApplyDiscount(String code, BigDecimal totalAmount) {
        DiscountCode discountCode = discountCodeRepository.findByCodeAndActiveTrue(code.toUpperCase())
                .orElseThrow(() -> new InvalidDiscountCodeException("Discount code not found or inactive: " + code));

        LocalDateTime now = LocalDateTime.now();

        if (now.isBefore(discountCode.getValidFrom()) || now.isAfter(discountCode.getValidUntil())) {
            throw new InvalidDiscountCodeException("Discount code is not within validity period");
        }

        if (discountCode.getMaxUses() != null && discountCode.getCurrentUses() >= discountCode.getMaxUses()) {
            throw new InvalidDiscountCodeException("Discount code has reached maximum usage limit");
        }

        if (discountCode.getMinBookingAmount() != null
                && totalAmount.compareTo(discountCode.getMinBookingAmount()) < 0) {
            throw new InvalidDiscountCodeException(
                    "Minimum booking amount of " + discountCode.getMinBookingAmount() + " not met");
        }

        BigDecimal discountAmount;
        if (discountCode.getDiscountType() == DiscountType.PERCENTAGE) {
            discountAmount = totalAmount.multiply(discountCode.getDiscountValue())
                    .divide(BigDecimal.valueOf(100), 2, java.math.RoundingMode.HALF_UP);
            if (discountCode.getMaxDiscountAmount() != null
                    && discountAmount.compareTo(discountCode.getMaxDiscountAmount()) > 0) {
                discountAmount = discountCode.getMaxDiscountAmount();
            }
        } else {
            discountAmount = discountCode.getDiscountValue();
        }

        // Increment usage
        discountCode.setCurrentUses(discountCode.getCurrentUses() + 1);
        discountCodeRepository.save(discountCode);

        log.info("Discount applied: code={}, totalAmount={}, discountAmount={}",
                code, totalAmount, discountAmount);

        return new DiscountResult(discountAmount, discountCode);
    }
}
