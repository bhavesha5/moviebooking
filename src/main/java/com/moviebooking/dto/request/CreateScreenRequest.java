package com.moviebooking.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CreateScreenRequest {

    @NotBlank
    private String name;

    @NotNull
    @Min(1)
    private Integer totalRows;

    @NotNull
    @Min(1)
    private Integer totalColumns;

    @NotEmpty
    private List<@Valid SeatLayoutConfig> seatLayout;
}
