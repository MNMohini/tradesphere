package com.bnagritech.tradesphere.order.dto;

import com.bnagritech.tradesphere.common.enums.DeliveryStatus;
import com.bnagritech.tradesphere.common.enums.OrderStatus;
import com.bnagritech.tradesphere.common.enums.PaymentStatus;
import com.bnagritech.tradesphere.order.model.OrderStatusHistory;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/** Lightweight row for order lists (no items, no history). */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class OrderSummaryResponse {

    private String id;
    private String orderNumber;
    private String outletCode;
    private String outletName;
    private String distributorId;
    private String distributorName;
    private String createdBy;
    private String createdByName;
    private String createdByRole;
    private String reportingToName;
    private String reportingToRole;
    private Instant orderDate;
    private int itemCount;
    private BigDecimal grandTotal;
    private BigDecimal pendingAmount;
    private OrderStatus status;
    private List<OrderStatusHistory> statusHistory;
    private PaymentStatus paymentStatus;
    private DeliveryStatus deliveryStatus;
}