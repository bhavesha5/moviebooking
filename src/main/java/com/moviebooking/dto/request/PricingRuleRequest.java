package com.moviebooking.dto.request;

import com.moviebooking.enums.DayType;
import com.moviebooking.enums.SeatType;
import jakarta.validation.constraints.DecimalMin;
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
public class PricingRuleRequest {

    @NotNull
    private SeatType seatType;

    @NotNull
    private DayType dayType;

    @NotNull
    @DecimalMin("0.01")
    private BigDecimal price;
}
