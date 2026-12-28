package com.bnagritech.tradesphere.activity.model;

import com.bnagritech.tradesphere.common.enums.OrderOutcome;
import com.bnagritech.tradesphere.common.enums.PaymentMode;
import com.bnagritech.tradesphere.common.enums.ShelfPosition;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * A product that was arranged or displayed, or one product sold / ordered to a customer.
 * Name and code are copies taken at the time.
 */
@Data
@Builder(toBuilder = true)
@AllArgsConstructor
@NoArgsConstructor
public class ActivityProduct {

    private String skuCode;
    private String productName;

    // Units placed on the shelf or display; for a sale or order, the units sold or ordered
    private Integer quantity;

    // Shelf facings (how many units face the customer). Sent instead of quantity, or with it.
    private Integer facings;

    private ShelfPosition shelfPosition;

    // ---- Only for a sale or order (outcome is set). Display products leave these empty. ----
    private OrderOutcome outcome;        // SOLD, ORDER_PLACED or DELIVERED
    private String leadNumber;           // the customer's number, e.g. LD-2627-000123; one customer can have several lines
    private String customerName;
    private String mobileNumber;         // in full for the person who recorded the sale; masked for everyone else
    private PaymentMode paymentMode;     // SOLD
    private BigDecimal unitPrice;
    private BigDecimal amount;           // quantity x unitPrice
    private String userName;             // the recorder's login name
    private String remarks;              // the remark given with the customer
    private Instant recordedAt;
}
