package com.bnagritech.tradesphere.outlet.dto;

import com.bnagritech.tradesphere.visit.dto.GeoPointDto;
import jakarta.validation.constraints.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class OutletAddressDto {

    @NotBlank(message = "address line1 is required")
    @Size(max = 200)
    private String line1;

    @Size(max = 200)
    private String line2;

    @Size(max = 100)
    private String area;

    @NotBlank(message = "city is required")
    @Size(max = 100)
    private String city;

    @Size(max = 100)
    private String district;

    @NotBlank(message = "state is required")
    @Size(max = 100)
    private String state;

    @NotBlank(message = "pinCode is required")
    @Pattern(regexp = "^[1-9][0-9]{5}$", message = "pinCode must be 6 digits")
    private String pinCode;

    @Size(max = 200)
    private String landmark;

    private GeoPointDto coordinate;

    @NotNull(message = "latitude is required")
    @DecimalMin("-90.0")
    @DecimalMax("90.0")
    private Double latitude;

    @NotNull(message = "longitude is required")
    @DecimalMin("-180.0")
    @DecimalMax("180.0")
    private Double longitude;

}
