package com.bnagritech.tradesphere.trip.dto;

import com.bnagritech.tradesphere.visit.dto.GeoPointDto;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** { "visitId": "VI000000012", "reason": "Road is closed", "location": { "latitude": 26.86, "longitude": 80.94 } } */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class SkipStopRequest {

    @NotBlank(message = "visitId is required")
    private String visitId;

    @NotBlank(message = "reason is required")
    @Size(max = 300, message = "reason is too long")
    private String reason;

    @NotNull(message = "location is required")
    @Valid
    private GeoPointDto location;
}
