package com.moviebooking.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BookingResponse {

    private Long id;
    private String status;
    private ShowResponse show;
    private List<SeatResponse> seats;
    private BigDecimal totalAmount;
    private String discountCode;
    private BigDecimal discountAmount;
    private BigDecimal finalAmount;
    private PaymentResponse payment;
    private LocalDateTime bookingTime;
}
