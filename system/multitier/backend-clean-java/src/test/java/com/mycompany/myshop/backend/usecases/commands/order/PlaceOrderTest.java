package com.mycompany.myshop.backend.usecases.commands.order;

import com.mycompany.myshop.backend.domain.entities.Order;
import com.mycompany.myshop.backend.domain.exceptions.ValidationException;
import com.mycompany.myshop.backend.domain.values.OrderStatus;
import com.mycompany.myshop.backend.domain.values.Product;
import com.mycompany.myshop.backend.domain.values.Promotion;
import com.mycompany.myshop.backend.domain.values.TaxRate;
import com.mycompany.myshop.backend.domain.gateways.ClockGateway;
import com.mycompany.myshop.backend.domain.gateways.ErpGateway;
import com.mycompany.myshop.backend.domain.gateways.PaymentGateway;
import com.mycompany.myshop.backend.domain.gateways.PaymentGatewayException;
import com.mycompany.myshop.backend.domain.values.Payment;
import com.mycompany.myshop.backend.domain.gateways.TaxGateway;
import com.mycompany.myshop.backend.domain.repositories.CouponRepository;
import com.mycompany.myshop.backend.domain.repositories.OrderRepository;
import com.mycompany.myshop.backend.domain.values.Country;
import com.mycompany.myshop.backend.domain.values.Money;
import com.mycompany.myshop.backend.domain.values.Rate;
import com.mycompany.myshop.backend.domain.values.Sku;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PlaceOrderTest {

    @Mock
    private OrderRepository orderRepository;
    @Mock
    private CouponRepository couponRepository;
    @Mock
    private ErpGateway erpGateway;
    @Mock
    private TaxGateway taxGateway;
    @Mock
    private ClockGateway clockGateway;
    @Mock
    private PaymentGateway paymentGateway;

    @InjectMocks
    private PlaceOrder placeOrder;

    // Every placed order takes a payment; approved unless a test says otherwise.
    @BeforeEach
    void approvePayments() {
        lenient().when(paymentGateway.pay(any(), any())).thenReturn(Payment.approved("PAY-000001"));
    }

    private static final Instant NORMAL_TIME = Instant.parse("2025-06-15T10:00:00Z");
    private static final Instant DEC_31_YEAR_END_BLACKOUT = Instant.parse("2025-12-31T23:59:00Z");

    @Test
    void placeOrderReturnsOrderNumberStartingWithOrd() {
        givenNormalTime();
        givenProductExists("BOOK-123", Money.of("10.00"));
        givenNoPromotion();
        givenTaxRate("US", Rate.of("0.10"));

        var result = placeOrder.execute(buildRequest("BOOK-123", 2, "US"));

        var captor = ArgumentCaptor.forClass(Order.class);
        verify(orderRepository).add(captor.capture());
        assertSavedOrder(captor.getValue(), result.value());
    }

    @Test
    void placeOrderPaysTheTotalWithTheDefaultTokenAndKeepsThePaymentReference() {
        givenNormalTime();
        givenProductExists("BOOK-123", Money.of("10.00"));
        givenNoPromotion();
        givenTaxRate("US", Rate.of("0.10"));

        placeOrder.execute(buildRequest("BOOK-123", 2, "US"));

        var amount = ArgumentCaptor.forClass(Money.class);
        verify(paymentGateway).pay(amount.capture(), eq("tok_approved"));
        assertThat(amount.getValue().amount()).isEqualByComparingTo("22.00");
        var captor = ArgumentCaptor.forClass(Order.class);
        verify(orderRepository).add(captor.capture());
        assertThat(captor.getValue().getPaymentReference()).isEqualTo("PAY-000001");
    }

    @Test
    void placeOrderRefusesWhenThePaymentIsDeclined() {
        givenNormalTime();
        givenProductExists("BOOK-123", Money.of("10.00"));
        givenNoPromotion();
        givenTaxRate("US", Rate.of("0.10"));
        when(paymentGateway.pay(any(), eq("tok_declined"))).thenReturn(Payment.declined());
        var request = buildRequest("BOOK-123", 2, "US");
        request.setPaymentToken("tok_declined");

        assertRefusal(request, null, "Payment was declined");
    }

    @Test
    void placeOrderStoresNothingWhenThePaymentProviderIsUnavailable() {
        givenNormalTime();
        givenProductExists("BOOK-123", Money.of("10.00"));
        givenNoPromotion();
        givenTaxRate("US", Rate.of("0.10"));
        when(paymentGateway.pay(any(), any())).thenThrow(new PaymentGatewayException("down"));

        assertThat(catchThrowable(() -> placeOrder.execute(buildRequest("BOOK-123", 2, "US"))))
                .isInstanceOf(PaymentGatewayException.class);
        verifyNoInteractions(orderRepository);
    }

    // Each of these refusals is thrown by a different step of the pipeline and none of them is
    // caught here -- that is what lets the method above read as the business sequence. The 422 the
    // caller ends up with is RefusalTranslatingUseCase's doing, and is tested there.
    @Test
    void placeOrderRefusesWhenOrderedOnYearEndBlackout() {
        when(clockGateway.getCurrentTime()).thenReturn(DEC_31_YEAR_END_BLACKOUT);

        assertRefusal(buildRequest("BOOK-123", 1, "US"), null, "December 31");
    }

    @Test
    void placeOrderRefusesWhenQuantityIsAboveTheStock() {
        givenNormalTime();
        when(erpGateway.getProductDetails(Sku.of("BOOK-123")))
                .thenReturn(Optional.of(new Product(Sku.of("BOOK-123"), Money.of("10.00"), 2)));

        assertRefusal(buildRequest("BOOK-123", 3, "US"), "quantity", "Only 2 units are in stock");
    }

    @Test
    void placeOrderRefusesWhenSkuUnknown() {
        givenNormalTime();
        when(erpGateway.getProductDetails(Sku.of("UNKNOWN"))).thenReturn(Optional.empty());

        assertRefusal(buildRequest("UNKNOWN", 1, "US"), "sku", "Product does not exist");
    }

    @Test
    void placeOrderRefusesWhenCountryUnknown() {
        givenNormalTime();
        givenProductExists("BOOK-123", Money.of("10.00"));
        givenNoPromotion();
        when(taxGateway.getTaxDetails(Country.of("XX"))).thenReturn(Optional.empty());

        assertRefusal(buildRequest("BOOK-123", 1, "XX"), "country", "Country does not exist");
    }

    private void assertRefusal(PlaceOrderRequest request, String field, String message) {
        assertThat(catchThrowable(() -> placeOrder.execute(request)))
                .isInstanceOfSatisfying(ValidationException.class, thrown -> {
                    assertThat(thrown.violation().field()).isEqualTo(field);
                    assertThat(thrown.violation().message()).contains(message);
                });
        verifyNoInteractions(orderRepository);
    }

    private void givenNormalTime() {
        when(clockGateway.getCurrentTime()).thenReturn(NORMAL_TIME);
    }

    private void givenProductExists(String sku, Money price) {
        when(erpGateway.getProductDetails(Sku.of(sku)))
                .thenReturn(Optional.of(new Product(Sku.of(sku), price)));
    }

    private void givenNoPromotion() {
        when(erpGateway.getPromotionDetails()).thenReturn(Promotion.inactive());
    }

    private void givenTaxRate(String country, Rate rate) {
        when(taxGateway.getTaxDetails(Country.of(country)))
                .thenReturn(Optional.of(new TaxRate(Country.of(country), rate)));
    }

    private PlaceOrderRequest buildRequest(String sku, int quantity, String country) {
        var request = new PlaceOrderRequest();
        request.setSku(sku);
        request.setQuantity(quantity);
        request.setCountry(country);
        return request;
    }

    private void assertSavedOrder(Order saved, PlaceOrderResponse response) {
        var pricing = saved.getPricing();

        assertThat(saved.getOrderNumber().value()).startsWith("ORD-").isEqualTo(response.orderNumber());
        assertThat(saved.getOrderTimestamp()).isEqualTo(NORMAL_TIME);
        assertThat(saved.getSku()).isEqualTo(Sku.of("BOOK-123"));
        assertThat(saved.getCountry()).isEqualTo(Country.of("US"));
        assertThat(pricing.quantity()).isEqualTo(2);
        assertThat(pricing.unitPrice()).isEqualTo(Money.of("10.00"));
        assertThat(pricing.basePrice()).isEqualTo(Money.of("20.00"));
        assertThat(pricing.discountRate()).isEqualTo(Rate.ZERO);
        assertThat(pricing.discountAmount()).isEqualTo(Money.ZERO);
        assertThat(pricing.subtotalPrice()).isEqualTo(Money.of("20.00"));
        assertThat(pricing.taxRate()).isEqualTo(Rate.of("0.10"));
        assertThat(pricing.taxAmount()).isEqualTo(Money.of("2.00"));
        assertThat(pricing.totalPrice()).isEqualTo(Money.of("22.00"));
        assertThat(saved.getStatus()).isEqualTo(OrderStatus.PLACED);
        assertThat(saved.getAppliedCouponCode()).isNull();
    }
}
