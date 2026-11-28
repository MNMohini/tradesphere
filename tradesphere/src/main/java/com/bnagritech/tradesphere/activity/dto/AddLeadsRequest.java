package com.bnagritech.tradesphere.activity.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/** Customers met during an activity; can be sent many times through the day. */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class AddLeadsRequest {

    @NotEmpty(message = "leads cannot be empty")
    @Size(max = 50, message = "Send at most 50 customers per call")
    @Valid
    private List<LeadRequest> leads;
}
