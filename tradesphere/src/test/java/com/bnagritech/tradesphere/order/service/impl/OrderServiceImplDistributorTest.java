package com.bnagritech.tradesphere.order.service.impl;

import com.bnagritech.tradesphere.auth.model.User;
import com.bnagritech.tradesphere.common.enums.OutletStatus;
import com.bnagritech.tradesphere.common.enums.ProductStatus;
import com.bnagritech.tradesphere.common.enums.ProductUnit;
import com.bnagritech.tradesphere.common.enums.UserRole;
import com.bnagritech.tradesphere.distributor.model.Distributor;
import com.bnagritech.tradesphere.distributor.repository.DistributorRepository;
import com.bnagritech.tradesphere.order.dto.CreateOrderRequest;
import com.bnagritech.tradesphere.order.dto.OrderItemRequest;
import com.bnagritech.tradesphere.order.dto.OrderResponse;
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
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OrderServiceImplDistributorTest {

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

        when(orderRepository.findByClientOrderId("CLIENT-1")).thenReturn(Optional.empty());
        when(outletRepository.findById("outlet-doc-1")).thenReturn(Optional.of(Outlet.builder()
                .id("outlet-doc-1").outletCode("OUT-000001").name("Sharma Store")
                .status(OutletStatus.ACTIVE).build()));
        when(productRepository.findBySkuCode("SKU-1")).thenReturn(Optional.of(Product.builder()
                .skuCode("SKU-1").name("Milk").unit(ProductUnit.PCS)
                .mrp(BigDecimal.TEN).sellingPrice(BigDecimal.TEN).status(ProductStatus.ACTIVE).build()));
        when(orderRepository.nextSequence(anyString())).thenReturn(1L);
        when(orderRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
    }

    private CreateOrderRequest request() {
        return CreateOrderRequest.builder()
                .clientOrderId("CLIENT-1")
                .outletCode("outlet-doc-1")
                .items(List.of(OrderItemRequest.builder().skuCode("SKU-1").quantity(2).build()))
                .build();
    }

    @Test
    void orderGetsTheDistributorThatServesItsOutlet() {
        when(distributorRepository.findByAssociatedOutletsContaining("OUT-000001")).thenReturn(List.of(
                Distributor.builder().distributorId("DST-002").distributorName("Gupta Agencies").build(),
                Distributor.builder().distributorId("DST-001").distributorName("Shree Traders").build()));

        OrderResponse response = service.createOrder(request(), rep);

        assertEquals("DST-001", response.getDistributorId());
        assertEquals("Shree Traders", response.getDistributorName());
        assertEquals("Sharma Store", response.getOutletName());
    }

    @Test
    void orderIsStillCreatedWithoutDistributorWhenNoneServesTheOutlet() {
        when(distributorRepository.findByAssociatedOutletsContaining("OUT-000001")).thenReturn(List.of());

        OrderResponse response = service.createOrder(request(), rep);

        assertNull(response.getDistributorId());
        assertNull(response.getDistributorName());
        assertEquals(new BigDecimal("20.00"), response.getGrandTotal());
    }
}
