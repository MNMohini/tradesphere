package com.bnagritech.tradesphere.activity.dto;

import com.bnagritech.tradesphere.activity.model.ActivitySaleItem;
import com.bnagritech.tradesphere.common.enums.OrderOutcome;
import com.bnagritech.tradesphere.common.enums.PaymentMode;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class LeadResponse {

    private String id;
    private String leadNumber;           // LD-2627-000123
    private String activityId;
    private String activityNumber;
    private String customerName;
    private String mobileNumber;         // masked for managers (98XXXXX210); full for the person who recorded it
    private OrderOutcome outcome;
    private List<ActivitySaleItem> items;
    private BigDecimal totalAmount;
    private PaymentMode paymentMode;
    private String remarks;
    private LocalDate followUpDate;
    private String userId;
    private String userName;
    private Instant recordedAt;
}
