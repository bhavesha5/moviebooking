package com.moviebooking.dto.request;

import com.moviebooking.enums.SeatType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SeatLayoutConfig {

    @NotBlank
    private String rowStart;

    @NotBlank
    private String rowEnd;

    @NotNull
    private SeatType seatType;
}
