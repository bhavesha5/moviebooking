package com.moviebooking.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CancellationResponse {

    private Long bookingId;
    private String status;
    private BigDecimal refundAmount;
    private BigDecimal refundPercentage;
    private String reason;
    private LocalDateTime cancellationTime;
}
