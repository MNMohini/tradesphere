package com.bnagritech.tradesphere.activity.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/** Starts a PLANNED activity at the venue. The location proves the person was there. */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class StartActivityRequest {

    @NotNull(message = "latitude is required")
    @DecimalMin("-90.0")
    @DecimalMax("90.0")
    private Double latitude;

    @NotNull(message = "longitude is required")
    @DecimalMin("-180.0")
    @DecimalMax("180.0")
    private Double longitude;

    @DecimalMin("0.0")
    private Double accuracyMeters;

    // The visit during which it is done (optional; outlet activities only)
    private String visitId;

    private Instant startedAt;      // phone time; server time if missing
}
