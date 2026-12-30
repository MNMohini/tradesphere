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

import java.util.List;

/**
 * {
 *   "origin": { "latitude": 26.85, "longitude": 80.95, "accuracyMeters": 12 },
 *   "visitIds": ["VI000000012", "VI000000015"]
 * }
 * visitIds is the route order. When it is left out, today's PLANNED visits are used in the order they were planned.
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class StartTripRequest {

    @NotNull(message = "origin is required")
    @Valid
    private GeoPointDto origin;

    @Size(max = 25, message = "A trip can have at most 25 outlets")
    private List<@NotBlank(message = "visitId cannot be blank") String> visitIds;
}
