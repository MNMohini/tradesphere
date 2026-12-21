package com.bnagritech.tradesphere.order.service.impl;

import com.bnagritech.tradesphere.auth.model.User;
import com.bnagritech.tradesphere.common.enums.OrderStatus;
import com.bnagritech.tradesphere.common.enums.OutletStatus;
import com.bnagritech.tradesphere.common.enums.PaymentMode;
import com.bnagritech.tradesphere.common.enums.PaymentStatus;
import com.bnagritech.tradesphere.common.enums.ProductStatus;
import com.bnagritech.tradesphere.common.enums.ProductUnit;
import com.bnagritech.tradesphere.common.enums.UserRole;
import com.bnagritech.tradesphere.distributor.repository.DistributorRepository;
import com.bnagritech.tradesphere.order.dto.CreateOrderRequest;
import com.bnagritech.tradesphere.order.dto.OrderItemRequest;
import com.bnagritech.tradesphere.order.dto.OrderResponse;
import com.bnagritech.tradesphere.order.dto.OrderSummaryResponse;
import com.bnagritech.tradesphere.order.dto.RecordPaymentRequest;
import com.bnagritech.tradesphere.order.dto.UpdateOrderRequest;
import com.bnagritech.tradesphere.order.model.Order;
import com.bnagritech.tradesphere.order.model.PaymentInfo;
import com.bnagritech.tradesphere.order.repository.OrderRepository;
import com.bnagritech.tradesphere.order.visibility.OrderTeamResolver;
import com.bnagritech.tradesphere.outlet.model.Outlet;
import com.bnagritech.tradesphere.outlet.repository.OutletRepository;
import com.bnagritech.tradesphere.product.model.Product;
import com.bnagritech.tradesphere.product.repository.ProductRepository;
import com.bnagritech.tradesphere.visit.repository.VisitRepository;
import jakarta.validation.Validator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OrderPaymentStatusTest {

    @Mock private OrderRepository orderRepository;
    @Mock private Validator validator;
    @Mock private OutletRepository outletRepository;
    @Mock private ProductRepository productRepository;
    @Mock private VisitRepository visitRepository;
    @Mock private OrderTeamResolver orderTeamResolver;
    @Mock private DistributorRepository distributorRepository;

    private OrderServiceImpl service;
    private User rep;

    @BeforeEach
    void setUp() {
        service = new OrderServiceImpl(orderRepository, validator, outletRepository, productRepository,
                visitRepository, orderTeamResolver, distributorRepository);
        rep = User.builder().id("rep-1").userName("rep1").fullName("Rep One")
                .role(UserRole.SALES_REPRESENTATIVE).build();
    }

    // One milk pack at 10.00: two packs make an order of 20.00
    private Product milk() {
        return Product.builder().skuCode("SKU-1").name("Milk").unit(ProductUnit.PCS)
                .mrp(BigDecimal.TEN).sellingPrice(BigDecimal.TEN).status(ProductStatus.ACTIVE).build();
    }

    private void stubCreateInputs() {
        when(orderRepository.findByClientOrderId("CLIENT-1")).thenReturn(Optional.empty());
        when(outletRepository.findById("outlet-doc-1")).thenReturn(Optional.of(Outlet.builder()
                .id("outlet-doc-1").outletCode("OUT-000001").name("Sharma Store")
                .status(OutletStatus.ACTIVE).build()));
        when(productRepository.findBySkuCode("SKU-1")).thenReturn(Optional.of(milk()));
        when(orderRepository.nextSequence(anyString())).thenReturn(1L);
        when(orderRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
    }

    private CreateOrderRequest createRequest(BigDecimal paidAmount) {
        return CreateOrderRequest.builder()
                .clientOrderId("CLIENT-1")
                .outletCode("outlet-doc-1")
                .items(List.of(OrderItemRequest.builder().skuCode("SKU-1").quantity(2).build()))
                .paymentMode(paidAmount == null ? null : PaymentMode.CASH)
                .paidAmount(paidAmount)
                .build();
    }

    @Test
    void orderPaidInFullIsPaidAndDated() {
        stubCreateInputs();

        OrderResponse response = service.createOrder(createRequest(new BigDecimal("20")), rep);

        assertEquals(PaymentStatus.PAID, response.getPayment().getPaymentStatus());
        assertNotNull(response.getPayment().getFinalPaymentDate());
    }

    @Test
    void orderPartlyPaidIsPartialWithoutADate() {
        stubCreateInputs();

        OrderResponse response = service.createOrder(createRequest(new BigDecimal("5")), rep);

        assertEquals(PaymentStatus.PARTIAL, response.getPayment().getPaymentStatus());
        assertNull(response.getPayment().getFinalPaymentDate());
    }

    @Test
    void orderWithNoPaymentIsPending() {
        stubCreateInputs();

        OrderResponse response = service.createOrder(createRequest(null), rep);

        assertEquals(PaymentStatus.PENDING, response.getPayment().getPaymentStatus());
    }

    @Test
    void recordingTheBalanceMakesThePartlyPaidOrderPaid() {
        Order order = Order.builder().id("order-1").createdBy(rep.getId()).status(OrderStatus.SUBMITTED)
                .grandTotal(new BigDecimal("20.00"))
                .payment(PaymentInfo.builder().paymentStatus(PaymentStatus.PARTIAL)
                        .paidAmount(new BigDecimal("5.00")).build())
                .build();
        when(orderRepository.findById("order-1")).thenReturn(Optional.of(order));
        when(orderTeamResolver.canViewOrder(rep, order)).thenReturn(true);
        when(orderRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        OrderResponse response = service.recordPayment("order-1", RecordPaymentRequest.builder()
                .amount(new BigDecimal("15")).paymentMode(PaymentMode.UPI).build(), rep);

        assertEquals(PaymentStatus.PAID, response.getPayment().getPaymentStatus());
        assertNotNull(response.getPayment().getFinalPaymentDate());
    }

    @Test
    void draftEditThatRaisesTheTotalTurnsPaidIntoPartialAndClearsThePaidDate() {
        Order draft = Order.builder().id("order-2").createdBy(rep.getId()).status(OrderStatus.DRAFT)
                .grandTotal(new BigDecimal("20.00")).items(new ArrayList<>())
                .payment(PaymentInfo.builder().paymentStatus(PaymentStatus.PAID)
                        .paidAmount(new BigDecimal("20.00")).paymentMode(PaymentMode.CASH)
                        .finalPaymentDate(Instant.parse("2026-12-01T10:00:00Z")).build())
                .build();
        when(orderRepository.findByIdAndCreatedByIn(eq("order-2"), any())).thenReturn(Optional.of(draft));
        when(productRepository.findBySkuCode("SKU-1")).thenReturn(Optional.of(milk()));
        when(orderRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        OrderResponse response = service.updateOrder("order-2", UpdateOrderRequest.builder()
                .items(List.of(OrderItemRequest.builder().skuCode("SKU-1").quantity(3).build())).build(), rep);

        assertEquals(new BigDecimal("30.00"), response.getGrandTotal());
        assertEquals(PaymentStatus.PARTIAL, response.getPayment().getPaymentStatus());
        assertNull(response.getPayment().getFinalPaymentDate());
    }

    @Test
    void orderSavedWithoutAPaymentRecordShowsPendingInTheDraftList() {
        Order order = Order.builder().id("order-3").createdBy(rep.getId()).status(OrderStatus.DRAFT)
                .grandTotal(new BigDecimal("20.00")).build();
        when(orderRepository.findByCreatedByInAndStatusOrderByOrderDateDesc(any(), eq(OrderStatus.DRAFT)))
                .thenReturn(List.of(order));

        List<OrderSummaryResponse> drafts = service.getMyDrafts(rep);

        assertEquals(PaymentStatus.PENDING, drafts.get(0).getPaymentStatus());
    }

    @Test
    void orderSavedWithAmountButNoStatusIsShownFromItsAmounts() {
        Order order = Order.builder().id("order-4").createdBy(rep.getId()).status(OrderStatus.DRAFT)
                .grandTotal(new BigDecimal("20.00"))
                .payment(PaymentInfo.builder().paidAmount(new BigDecimal("20.00")).build())
                .build();
        when(orderRepository.findByCreatedByInAndStatusOrderByOrderDateDesc(any(), eq(OrderStatus.DRAFT)))
                .thenReturn(List.of(order));

        List<OrderSummaryResponse> drafts = service.getMyDrafts(rep);

        assertEquals(PaymentStatus.PAID, drafts.get(0).getPaymentStatus());
    }
}
