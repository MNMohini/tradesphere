package com.bnagritech.tradesphere.trip.dto;

import com.bnagritech.tradesphere.visit.dto.GeoPointDto;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** { "location": {...}, "reason": "Last outlet done" }. The body itself may be empty, and location is optional. */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class EndTripRequest {

    @Valid
    private GeoPointDto location;

    @Size(max = 100, message = "reason is too long")
    private String reason;
}
