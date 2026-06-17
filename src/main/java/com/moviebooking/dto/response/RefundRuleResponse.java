package com.moviebooking.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RefundRuleResponse {

    private Integer hoursBeforeShowMin;
    private Integer hoursBeforeShowMax;
    private BigDecimal refundPercentage;
}
