package com.mycompany.myshop.backend.usecases.commands.order;

import com.mycompany.myshop.backend.domain.entities.Coupon;
import com.mycompany.myshop.backend.domain.entities.Order;
import com.mycompany.myshop.backend.domain.exceptions.ValidationException;
import com.mycompany.myshop.backend.domain.gateways.ClockGateway;
import com.mycompany.myshop.backend.domain.gateways.ErpGateway;
import com.mycompany.myshop.backend.domain.gateways.PaymentGateway;
import com.mycompany.myshop.backend.domain.values.Money;
import com.mycompany.myshop.backend.domain.gateways.TaxGateway;
import com.mycompany.myshop.backend.domain.repositories.CouponRepository;
import com.mycompany.myshop.backend.domain.repositories.OrderRepository;
import com.mycompany.myshop.backend.domain.services.YearEndBlackoutPolicy;
import com.mycompany.myshop.backend.domain.values.Country;
import com.mycompany.myshop.backend.domain.values.CouponCode;
import com.mycompany.myshop.backend.domain.values.OrderNumber;
import com.mycompany.myshop.backend.domain.values.OrderPricing;
import com.mycompany.myshop.backend.domain.values.Product;
import com.mycompany.myshop.backend.domain.values.Rate;
import com.mycompany.myshop.backend.domain.values.Sku;
import com.mycompany.myshop.backend.common.Result;
import com.mycompany.myshop.backend.usecases.UseCase;
import com.mycompany.myshop.backend.usecases.UseCaseError;

import java.util.Optional;

public class PlaceOrder implements UseCase<PlaceOrderRequest, PlaceOrderResponse> {

    private static final String MSG_COUPON_DOES_NOT_EXIST = "Coupon code %s does not exist";

    // The token paid with when the request names none; the payment provider approves it.
    static final String DEFAULT_PAYMENT_TOKEN = "tok_approved";

    private static final String MSG_PAYMENT_DECLINED = "Payment was declined";

    private final OrderRepository orderRepository;
    private final CouponRepository couponRepository;
    private final ErpGateway erpGateway;
    private final TaxGateway taxGateway;
    private final ClockGateway clockGateway;
    private final PaymentGateway paymentGateway;

    public PlaceOrder(OrderRepository orderRepository, CouponRepository couponRepository,
                      ErpGateway erpGateway, TaxGateway taxGateway, ClockGateway clockGateway,
                      PaymentGateway paymentGateway) {
        this.orderRepository = orderRepository;
        this.couponRepository = couponRepository;
        this.erpGateway = erpGateway;
        this.taxGateway = taxGateway;
        this.clockGateway = clockGateway;
        this.paymentGateway = paymentGateway;
    }

    // No try and no catch. Every step below can refuse, and each one says so by throwing; the
    // translation into a returned error happens once, in RefusalTranslatingUseCase, for this use
    // case and every other. What is left here is the business sequence and nothing else -- six
    // fallible steps read top to bottom, with no step unwrapping the one before it.
    //
    // This is the case that decides the rule. Written with a returned Result, the six steps become
    // six unwrap-and-return blocks around four values that all have to be in scope at once for the
    // single call to OrderPricing.price -- a fan-in, not a chain, which is the shape Java's lack of
    // a `?` operator punishes hardest.
    @Override
    public Result<PlaceOrderResponse, UseCaseError> execute(PlaceOrderRequest request) {
        var couponCode = CouponCode.ofNullable(request.getCouponCode());
        var orderTimestamp = clockGateway.getCurrentTime();

        YearEndBlackoutPolicy.requirePlacementAllowed(orderTimestamp);

        var sku = Sku.of(request.getSku());
        var product = productOf(sku);
        product.requireAvailable(request.getQuantity());
        var unitPrice = product.price();
        var promotionFactor = erpGateway.getPromotionDetails().factor();
        var coupon = findCoupon(couponCode);
        var discountRate = coupon
                .map(applicable -> applicable.discountAt(orderTimestamp))
                .orElse(Rate.ZERO);
        var country = Country.of(request.getCountry());
        var taxRate = taxRateOf(country);

        var pricing = OrderPricing.price(unitPrice, request.getQuantity(), promotionFactor,
                discountRate, taxRate);

        // The order records the code of the coupon that was applied, and there is no other case: a
        // Coupon cannot exist with a non-positive rate (its own constructor forbids it), so asking
        // whether the discount was positive was asking Coupon's invariant a second time, in a second
        // place. One owner, one expression.
        var appliedCouponCode = coupon.map(Coupon::getCode).orElse(null);
        var orderNumber = OrderNumber.generate();

        // The coupon is redeemed first and the payment taken last, once every step that can refuse the
        // order has passed: a payment is never taken for an order that is not placed (UC-001 BR-13).
        redeem(appliedCouponCode);
        var paymentReference = takePayment(pricing.totalPrice(), request.getPaymentToken());

        var caller = request.getCaller();
        var order = Order.place(orderNumber, orderTimestamp, country, sku, pricing, appliedCouponCode,
                caller == null ? null : caller.subject(), caller == null ? null : caller.username(),
                paymentReference);

        orderRepository.add(order);

        return Result.ok(new PlaceOrderResponse(orderNumber.value()));
    }

    private void redeem(CouponCode appliedCouponCode) {
        if (appliedCouponCode == null) {
            return;
        }
        if (!couponRepository.tryRedeem(appliedCouponCode)) {
            // Nothing is stored and no payment is taken: the refusal ends the transaction.
            throw Coupon.usageLimitReached(appliedCouponCode);
        }
    }

    // Returns the provider's payment reference for the order's total.
    private String takePayment(Money totalPrice, String paymentToken) {
        // Nothing to pay for a free order (a full discount), so the provider is not asked to take 0.00.
        if (totalPrice.amount().signum() <= 0) {
            return null;
        }
        var token = paymentToken == null || paymentToken.isBlank() ? DEFAULT_PAYMENT_TOKEN : paymentToken;
        var payment = paymentGateway.pay(totalPrice, token);
        if (!payment.approved()) {
            // A refusal like any other: the transaction ends with nothing stored and no coupon use.
            throw new ValidationException(MSG_PAYMENT_DECLINED);
        }
        return payment.reference();
    }

    private Optional<Coupon> findCoupon(Optional<CouponCode> requestedCode) {
        if (requestedCode.isEmpty()) {
            return Optional.empty();
        }
        var couponCode = requestedCode.get();

        var coupon = couponRepository.findByCode(couponCode);
        if (coupon.isEmpty()) {
            throw new ValidationException(CouponCode.FIELD_NAME,
                    String.format(MSG_COUPON_DOES_NOT_EXIST, couponCode));
        }

        return coupon;
    }

    private Product productOf(Sku sku) {
        var product = erpGateway.getProductDetails(sku);
        if (product.isEmpty()) {
            throw new ValidationException(Sku.FIELD_NAME, "Product does not exist for SKU: " + sku);
        }

        return product.get();
    }

    private Rate taxRateOf(Country country) {
        var taxRate = taxGateway.getTaxDetails(country);
        if (taxRate.isEmpty()) {
            throw new ValidationException("country", "Country does not exist: " + country);
        }

        return taxRate.get().rate();
    }

}
