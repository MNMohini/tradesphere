package com.bnagritech.tradesphere.order.service.impl;

import com.bnagritech.tradesphere.TradeSphereApplication;
import com.bnagritech.tradesphere.auth.model.User;
import com.bnagritech.tradesphere.auth.repository.UserRepository;
import com.bnagritech.tradesphere.common.enums.OutletStatus;
import com.bnagritech.tradesphere.common.enums.PaymentMode;
import com.bnagritech.tradesphere.common.enums.PaymentStatus;
import com.bnagritech.tradesphere.common.enums.ProductStatus;
import com.bnagritech.tradesphere.common.enums.ProductUnit;
import com.bnagritech.tradesphere.common.enums.UserRole;
import com.bnagritech.tradesphere.order.dto.CreateOrderRequest;
import com.bnagritech.tradesphere.order.dto.OrderItemRequest;
import com.bnagritech.tradesphere.order.dto.OrderResponse;
import com.bnagritech.tradesphere.order.dto.RecordPaymentRequest;
import com.bnagritech.tradesphere.order.model.Order;
import com.bnagritech.tradesphere.order.repository.OrderRepository;
import com.bnagritech.tradesphere.order.service.OrderService;
import com.bnagritech.tradesphere.outlet.model.Outlet;
import com.bnagritech.tradesphere.outlet.repository.OutletRepository;
import com.bnagritech.tradesphere.product.model.Product;
import com.bnagritech.tradesphere.product.repository.ProductRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.test.context.TestPropertySource;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Records a payment through the real service and reads the order back from MongoDB, to see whether the
 * stored payment status changes. Uses the local test database only, and removes what it creates.
 */
@SpringBootTest(classes = TradeSphereApplication.class)
@TestPropertySource(properties = {
        "MONGO_URI=mongodb://localhost:27017/tradesphere_test",
        "JWT_SECRET=context-test-only-jwt-secret-0123456789",
        "MAIL_TENANT_ID=test",
        "MAIL_CLIENT_ID=test",
        "MAIL_CLIENT_SECRET=test",
        "MAIL_FROM=test@example.com",
        "MAIL_USERNAME=test",
        "MAIL_PASSWORD=test",
        "PUBLIC_KEY=test-public-key",
        "PRIVATE_KEY=test-private-key",
        "IMAGEKIT_URL_ENDPOINT=https://ik.example.invalid"
})
class OrderPaymentPersistenceTest {

    @Autowired private OrderService orderService;
    @Autowired private OrderRepository orderRepository;
    @Autowired private OutletRepository outletRepository;
    @Autowired private ProductRepository productRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private MongoTemplate mongoTemplate;

    private String orderId;
    private String outletId;
    private String productId;
    private String userId;

    @BeforeAll
    static void requireLocalMongoDb() {
        assumeTrue(isListening("localhost", 27017), "No MongoDB on localhost:27017; start one to run this test");
    }

    @AfterEach
    void removeWhatTheTestCreated() {
        if (orderId != null) orderRepository.deleteById(orderId);
        if (outletId != null) outletRepository.deleteById(outletId);
        if (productId != null) productRepository.deleteById(productId);
        if (userId != null) userRepository.deleteById(userId);
    }

    @Test
    void recordedPaymentChangesThePaymentStatusInTheDatabase() {
        String tag = UUID.randomUUID().toString().substring(0, 8);

        User rep = userRepository.save(User.builder().userName("pay-rep-" + tag).fullName("Payment Rep")
                .role(UserRole.SALES_REPRESENTATIVE).build());
        userId = rep.getId();

        Outlet outlet = outletRepository.save(Outlet.builder().outletCode("PAY-OUT-" + tag)
                .name("Payment Test Store").status(OutletStatus.ACTIVE).build());
        outletId = outlet.getId();

        String sku = "PAY-SKU-" + tag;
        Product product = productRepository.save(Product.builder().skuCode(sku).name("Test milk")
                .unit(ProductUnit.PCS).mrp(BigDecimal.TEN).sellingPrice(BigDecimal.TEN)
                .status(ProductStatus.ACTIVE).build());
        productId = product.getId();

        OrderResponse created = orderService.createOrder(CreateOrderRequest.builder()
                .clientOrderId("PAY-" + tag)
                .outletCode(outletId)
                .items(List.of(OrderItemRequest.builder().skuCode(sku).quantity(2).build()))
                .paymentMode(PaymentMode.CASH)
                .paidAmount(new BigDecimal("5"))
                .build(), rep);
        orderId = created.getId();
        assertEquals(PaymentStatus.PARTIAL, created.getPayment().getPaymentStatus());

        OrderResponse afterPayment = orderService.recordPayment(orderId, RecordPaymentRequest.builder()
                .amount(new BigDecimal("15")).paymentMode(PaymentMode.UPI).build(), rep);
        assertEquals(PaymentStatus.PAID, afterPayment.getPayment().getPaymentStatus());

        Order stored = mongoTemplate.findById(orderId, Order.class);
        assertEquals(PaymentStatus.PAID, stored.getPayment().getPaymentStatus());
    }

    private static boolean isListening(String host, int port) {
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(host, port), 1000);
            return true;
        } catch (IOException e) {
            return false;
        }
    }
}
