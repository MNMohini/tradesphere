package com.bnagritech.tradesphere.activity.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * A manager approves a plan (approved = true) so the person can start it, or sends it back
 * (approved = false). A reason is required when sending it back.
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class ReviewPlanRequest {

    @NotNull(message = "approved is required (true to approve, false to send the plan back)")
    private Boolean approved;

    @Size(max = 500)
    private String remarks;
}
