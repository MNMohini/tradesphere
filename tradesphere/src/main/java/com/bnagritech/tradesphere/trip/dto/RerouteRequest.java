package com.bnagritech.tradesphere.trip.dto;

import com.bnagritech.tradesphere.visit.dto.GeoPointDto;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** { "location": { "latitude": 26.86, "longitude": 80.94, "accuracyMeters": 10 } } */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class RerouteRequest {

    @NotNull(message = "location is required")
    @Valid
    private GeoPointDto location;
}
