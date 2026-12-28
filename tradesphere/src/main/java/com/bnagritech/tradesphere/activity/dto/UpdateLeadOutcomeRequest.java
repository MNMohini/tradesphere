package com.bnagritech.tradesphere.activity.dto;

import com.bnagritech.tradesphere.common.enums.OrderOutcome;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** The recorder changes the outcome of a customer's order once it is known, e.g. ORDER_PLACED -> DELIVERED. */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class UpdateLeadOutcomeRequest {

    @NotNull(message = "outcome is required")
    private OrderOutcome outcome;
}
