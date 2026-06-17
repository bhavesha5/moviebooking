package com.moviebooking.controller.admin;

import com.moviebooking.dto.request.CreateDiscountCodeRequest;
import com.moviebooking.dto.response.DiscountCodeResponse;
import com.moviebooking.entity.DiscountCode;
import com.moviebooking.service.DiscountService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/admin/discount-codes")
@RequiredArgsConstructor
public class AdminDiscountCodeController {

    private final DiscountService discountService;

    @PostMapping
    public ResponseEntity<DiscountCodeResponse> create(
            @Valid @RequestBody CreateDiscountCodeRequest request) {
        DiscountCode discountCode = discountService.createDiscountCode(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(toDiscountCodeResponse(discountCode));
    }

    @GetMapping
    public ResponseEntity<List<DiscountCodeResponse>> getAll() {
        List<DiscountCode> codes = discountService.getAllDiscountCodes();
        List<DiscountCodeResponse> response = codes.stream()
                .map(this::toDiscountCodeResponse)
                .toList();
        return ResponseEntity.ok(response);
    }

    @GetMapping("/{code}")
    public ResponseEntity<DiscountCodeResponse> getByCode(@PathVariable String code) {
        DiscountCode discountCode = discountService.getByCode(code);
        return ResponseEntity.ok(toDiscountCodeResponse(discountCode));
    }

    @PutMapping("/{code}")
    public ResponseEntity<DiscountCodeResponse> update(@PathVariable String code,
                                                       @Valid @RequestBody CreateDiscountCodeRequest request) {
        DiscountCode discountCode = discountService.updateDiscountCode(code, request);
        return ResponseEntity.ok(toDiscountCodeResponse(discountCode));
    }

    @DeleteMapping("/{code}")
    public ResponseEntity<Void> deactivate(@PathVariable String code) {
        discountService.deactivateDiscountCode(code);
        return ResponseEntity.noContent().build();
    }

    private DiscountCodeResponse toDiscountCodeResponse(DiscountCode dc) {
        return DiscountCodeResponse.builder()
                .id(dc.getId())
                .code(dc.getCode())
                .discountType(dc.getDiscountType().name())
                .discountValue(dc.getDiscountValue())
                .maxUses(dc.getMaxUses())
                .currentUses(dc.getCurrentUses())
                .validFrom(dc.getValidFrom())
                .validUntil(dc.getValidUntil())
                .minBookingAmount(dc.getMinBookingAmount())
                .maxDiscountAmount(dc.getMaxDiscountAmount())
                .active(dc.getActive())
                .build();
    }
}
