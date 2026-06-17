package com.moviebooking.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ShowResponse {

    private Long id;
    private String movieTitle;
    private String theaterName;
    private String screenName;
    private LocalDateTime startTime;
    private LocalDateTime endTime;
    private String pricingTierName;
}
