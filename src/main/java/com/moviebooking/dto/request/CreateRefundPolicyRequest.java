package com.moviebooking.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CreateRefundPolicyRequest {

    @NotBlank
    private String name;

    private boolean isDefault;

    @NotEmpty
    private List<@Valid RefundRuleRequest> refundRules;
}
