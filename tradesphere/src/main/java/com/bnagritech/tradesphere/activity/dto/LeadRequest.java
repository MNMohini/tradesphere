package com.bnagritech.tradesphere.activity.dto;

import com.bnagritech.tradesphere.common.enums.OrderOutcome;
import com.bnagritech.tradesphere.common.enums.PaymentMode;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** One customer met during the activity. */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class LeadRequest {

    @NotBlank(message = "customerName is required")
    @Size(max = 100)
    private String customerName;

    // Indian mobile: 10 digits starting 6-9, optionally with +91 / 91 / 0 in front
    @NotBlank(message = "mobileNumber is required")
    @Pattern(regexp = "^(\\+91[\\-\\s]?|91|0)?[6-9]\\d{4}\\s?\\d{5}$",
            message = "mobileNumber must be a valid 10-digit Indian mobile number")
    private String mobileNumber;

    // The customer agreed that we keep and use the number (India's DPDP Act)
    @AssertTrue(message = "consentGiven must be true to save the customer's number")
    private boolean consentGiven;

    @NotNull(message = "outcome is required")
    private OrderOutcome outcome;

    // Required for SOLD and ORDER_PLACED; not allowed otherwise
    @Valid
    @Size(max = 50, message = "At most 50 items")
    private List<LeadItemRequest> items;

    private PaymentMode paymentMode;    // for SOLD

    @Size(max = 500)
    private String remarks;

    private LocalDate followUpDate;

    private Instant recordedAt;         // phone time; server time if missing
}
