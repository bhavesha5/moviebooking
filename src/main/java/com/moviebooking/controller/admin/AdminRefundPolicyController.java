package com.moviebooking.controller.admin;

import com.moviebooking.dto.request.CreateRefundPolicyRequest;
import com.moviebooking.dto.response.RefundPolicyResponse;
import com.moviebooking.dto.response.RefundRuleResponse;
import com.moviebooking.entity.RefundPolicy;
import com.moviebooking.service.RefundService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/v1/admin/refund-policies")
@RequiredArgsConstructor
public class AdminRefundPolicyController {

    private final RefundService refundService;

    @PostMapping
    public ResponseEntity<RefundPolicyResponse> create(
            @Valid @RequestBody CreateRefundPolicyRequest request) {
        List<RefundPolicy> policies = refundService.createRefundPolicy(
                request.getName(), request.isDefault(), request.getRefundRules());
        return ResponseEntity.status(HttpStatus.CREATED).body(toRefundPolicyResponse(policies));
    }

    @GetMapping
    public ResponseEntity<List<String>> getAllNames() {
        List<String> names = refundService.getAllRefundPolicyNames();
        return ResponseEntity.ok(names);
    }

    @GetMapping("/{name}")
    public ResponseEntity<RefundPolicyResponse> getByName(@PathVariable String name) {
        List<RefundPolicy> policies = refundService.getRefundPolicyByName(name);
        return ResponseEntity.ok(toRefundPolicyResponse(policies));
    }

    @PutMapping("/{name}")
    public ResponseEntity<RefundPolicyResponse> update(@PathVariable String name,
                                                       @Valid @RequestBody CreateRefundPolicyRequest request) {
        List<RefundPolicy> policies = refundService.updateRefundPolicy(
                name, request.isDefault(), request.getRefundRules());
        return ResponseEntity.ok(toRefundPolicyResponse(policies));
    }

    @DeleteMapping("/{name}")
    public ResponseEntity<Void> deactivate(@PathVariable String name) {
        refundService.deleteRefundPolicy(name);
        return ResponseEntity.noContent().build();
    }

    private RefundPolicyResponse toRefundPolicyResponse(List<RefundPolicy> policies) {
        if (policies.isEmpty()) {
            return RefundPolicyResponse.builder().build();
        }
        RefundPolicy first = policies.get(0);
        List<RefundRuleResponse> rules = policies.stream()
                .map(p -> RefundRuleResponse.builder()
                        .hoursBeforeShowMin(p.getHoursBeforeShowMin())
                        .hoursBeforeShowMax(p.getHoursBeforeShowMax())
                        .refundPercentage(p.getRefundPercentage())
                        .build())
                .collect(Collectors.toList());
        return RefundPolicyResponse.builder()
                .name(first.getName())
                .isDefault(first.getIsDefault())
                .rules(rules)
                .build();
    }
}
