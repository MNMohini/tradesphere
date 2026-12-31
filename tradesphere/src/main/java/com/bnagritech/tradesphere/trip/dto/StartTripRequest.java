package com.bnagritech.tradesphere.trip.dto;

import com.bnagritech.tradesphere.visit.dto.GeoPointDto;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * {
 *   "origin": { "latitude": 26.85, "longitude": 80.95, "accuracyMeters": 12 }
 * }
 * The trip goes through all of today's PLANNED visits, and the server chooses the order (the shortest route).
 * Older apps also send "visitIds" with an order of their own; it is ignored.
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class StartTripRequest {

    @NotNull(message = "origin is required")
    @Valid
    private GeoPointDto origin;
}
