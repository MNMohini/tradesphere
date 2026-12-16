package com.bnagritech.tradesphere.outlet.dto;

import com.bnagritech.tradesphere.common.enums.OutletStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Approve or unblock (ACTIVE), block (BLOCKED), deactivate (INACTIVE), reactivate (ACTIVE),
 * or send back for approval (PENDING_APPROVAL). A reason is required for BLOCKED and INACTIVE.
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class UpdateOutletStatusRequest {

    @NotNull(message = "status is required")
    private OutletStatus status;

    @Size(max = 500)
    private String remarks;
}
