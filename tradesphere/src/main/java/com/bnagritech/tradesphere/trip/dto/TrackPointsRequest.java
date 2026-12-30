package com.bnagritech.tradesphere.trip.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/** { "points": [ { "latitude": 26.85, "longitude": 80.95, "accuracyMeters": 8, "clientPointId": "..." } ] } */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class TrackPointsRequest {

    @NotEmpty(message = "points cannot be empty")
    @Size(max = 100, message = "Send at most 100 points per request")
    @Valid
    private List<TripPointRequest> points;
}
