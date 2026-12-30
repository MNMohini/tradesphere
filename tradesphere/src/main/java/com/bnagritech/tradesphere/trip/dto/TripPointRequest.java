package com.bnagritech.tradesphere.trip.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/** One GPS reading from the phone. */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class TripPointRequest {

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

    @DecimalMin("0.0")
    private Double speedMps;

    @DecimalMin("0.0")
    @DecimalMax("360.0")
    private Double headingDeg;

    // true when the phone reports a mock (spoofed) location. Stored, and the point is not used for distance
    private Boolean isMock;

    // Phone time. Points that were recorded offline keep their own time. Server time is used when missing.
    private Instant recordedAt;

    // Made by the app for each point. A retried batch will not store a point twice.
    @NotBlank(message = "clientPointId is required")
    @Size(max = 64, message = "clientPointId is too long")
    private String clientPointId;
}
