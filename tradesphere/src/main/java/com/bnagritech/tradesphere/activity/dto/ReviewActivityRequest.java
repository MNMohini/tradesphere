package com.bnagritech.tradesphere.activity.dto;

import com.bnagritech.tradesphere.common.enums.ActivityStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** A manager accepts (VERIFIED) or refuses (REJECTED) an activity. A reason is required when refusing. */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class ReviewActivityRequest {

    @NotNull(message = "status is required (VERIFIED or REJECTED)")
    private ActivityStatus status;

    @Size(max = 500)
    private String remarks;
}
