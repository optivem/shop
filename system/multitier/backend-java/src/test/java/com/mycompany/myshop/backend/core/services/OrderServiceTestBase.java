package com.mycompany.myshop.backend.core.services;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

import com.mycompany.myshop.backend.core.dtos.PlaceOrderRequest;
import com.mycompany.myshop.backend.core.dtos.external.ErpGetPromotionResponse;
import com.mycompany.myshop.backend.core.dtos.external.ErpProductDetailsResponse;
import com.mycompany.myshop.backend.core.dtos.external.TaxDetailsResponse;
import com.mycompany.myshop.backend.core.outbox.OutboxStore;
import com.mycompany.myshop.backend.core.repositories.OrderRepository;
import com.mycompany.myshop.backend.core.services.external.ClockGateway;
import com.mycompany.myshop.backend.core.services.external.ErpGateway;
import com.mycompany.myshop.backend.core.dtos.external.PaymentPayResponse;
import com.mycompany.myshop.backend.core.services.external.PaymentGateway;
import com.mycompany.myshop.backend.core.services.external.TaxGateway;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** The OrderService under test with its mocked collaborators, and the given-helpers its test classes share. */
@ExtendWith(MockitoExtension.class)
abstract class OrderServiceTestBase {

    protected static final Instant NORMAL_TIME = Instant.parse("2025-06-15T10:00:00Z");

    @Mock
    protected OrderRepository orderRepository;
    @Mock
    protected ErpGateway erpGateway;
    @Mock
    protected TaxGateway taxGateway;
    @Mock
    protected ClockGateway clockGateway;
    @Mock
    protected CouponService couponService;
    @Mock
    protected IdempotencyKeyStore idempotencyKeyStore;
    @Mock
    protected OutboxStore outboxStore;
    @Mock
    protected PaymentGateway paymentGateway;

    @InjectMocks
    protected OrderService orderService;

    // Every placed order takes a payment; approved unless a test says otherwise.
    @BeforeEach
    void approvePayments() {
        var payment = new PaymentPayResponse();
        payment.setStatus(PaymentPayResponse.APPROVED);
        payment.setPaymentReference("PAY-000001");
        lenient().when(paymentGateway.pay(any(), any())).thenReturn(payment);
    }

    protected void givenNormalTime() {
        when(clockGateway.getCurrentTime()).thenReturn(NORMAL_TIME);
    }

    protected void givenProductExists(String sku, BigDecimal price) {
        var product = new ErpProductDetailsResponse();
        product.setPrice(price);
        when(erpGateway.getProductDetails(sku)).thenReturn(Optional.of(product));
    }

    protected void givenNoPromotion() {
        var promotion = new ErpGetPromotionResponse();
        promotion.setPromotionActive(false);
        promotion.setDiscount(BigDecimal.ONE);
        when(erpGateway.getPromotionDetails()).thenReturn(promotion);
    }

    protected void givenTaxRate(String country, BigDecimal rate) {
        var taxDetails = new TaxDetailsResponse();
        taxDetails.setTaxRate(rate);
        when(taxGateway.getTaxDetails(country)).thenReturn(Optional.of(taxDetails));
    }

    protected void givenNoDiscount() {
        when(couponService.getDiscount(null)).thenReturn(BigDecimal.ZERO);
    }

    protected PlaceOrderRequest buildRequest(String sku, int quantity, String country) {
        var request = new PlaceOrderRequest();
        request.setSku(sku);
        request.setQuantity(quantity);
        request.setCountry(country);
        return request;
    }
}
