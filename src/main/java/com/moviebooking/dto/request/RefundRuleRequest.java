package com.moviebooking.dto.request;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RefundRuleRequest {

    @NotNull
    @Min(0)
    private Integer hoursBeforeShowMin;

    @NotNull
    @Min(1)
    private Integer hoursBeforeShowMax;

    @NotNull
    @DecimalMin("0")
    @DecimalMax("100")
    private BigDecimal refundPercentage;
}
