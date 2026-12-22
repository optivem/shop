package com.mycompany.myshop.backend.core.services;

import com.mycompany.myshop.backend.core.dtos.external.ErpProductDetailsResponse;
import com.mycompany.myshop.backend.core.dtos.BrowseOrderHistoryResponse;
import com.mycompany.myshop.backend.core.dtos.CurrentUser;
import com.mycompany.myshop.backend.core.dtos.PlaceOrderRequest;
import com.mycompany.myshop.backend.core.dtos.PlaceOrderResponse;
import com.mycompany.myshop.backend.core.dtos.RecallSkuResponse;
import com.mycompany.myshop.backend.core.dtos.ShippingAddress;
import com.mycompany.myshop.backend.core.dtos.TrackOrderResponse;
import com.mycompany.myshop.backend.core.dtos.ViewOrderDetailsResponse;
import com.mycompany.myshop.backend.core.entities.Address;
import com.mycompany.myshop.backend.core.entities.Order;
import com.mycompany.myshop.backend.core.entities.OrderStatus;
import com.mycompany.myshop.backend.core.exceptions.NotExistValidationException;
import com.mycompany.myshop.backend.core.exceptions.ValidationException;
import com.mycompany.myshop.backend.core.outbox.OrderPlaced;
import com.mycompany.myshop.backend.core.outbox.OutboxStore;
import com.mycompany.myshop.backend.core.repositories.OrderRepository;
import com.mycompany.myshop.backend.core.services.external.CarrierGateway;
import com.mycompany.myshop.backend.core.services.external.ClockGateway;
import com.mycompany.myshop.backend.core.services.external.ErpGateway;
import com.mycompany.myshop.backend.core.services.external.PaymentGateway;
import com.mycompany.myshop.backend.core.services.external.TaxGateway;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.Month;
import java.time.MonthDay;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

@Service
public class OrderService {

    private static final Logger log = LoggerFactory.getLogger(OrderService.class);

    /** The status a successful place-order answers with (201 Created); stored with an idempotency key. */
    public static final int PLACE_ORDER_STATUS = 201;

    /** The token paid with when the request names none; the payment provider approves it. */
    static final String DEFAULT_PAYMENT_TOKEN = "tok_approved";

    static final String PAYMENT_DECLINED = "Payment was declined";

    private static final int MONEY_SCALE = 2;
    private static final int RATE_SCALE = 4;
    private static final MonthDay YEAR_END_RESTRICTED_MONTH_DAY = MonthDay.of(Month.DECEMBER, 31);
    private static final LocalTime YEAR_END_RESTRICTED_TIME_START = LocalTime.of(23, 59);

    private final OrderRepository orderRepository;
    private final ErpGateway erpGateway;
    private final TaxGateway taxGateway;
    private final ClockGateway clockGateway;
    private final CouponService couponService;
    private final IdempotencyKeyStore idempotencyKeyStore;
    private final OutboxStore outboxStore;
    private final PaymentGateway paymentGateway;
    private final CarrierGateway carrierGateway;
    private final ShipmentTracker shipmentTracker;

    // one arg per collaborator -- the order flow calls each external system and store it names
    @SuppressWarnings("java:S107")
    public OrderService(OrderRepository orderRepository, ErpGateway erpGateway, TaxGateway taxGateway, ClockGateway clockGateway,
                        CouponService couponService, IdempotencyKeyStore idempotencyKeyStore, OutboxStore outboxStore,
                        PaymentGateway paymentGateway, CarrierGateway carrierGateway, ShipmentTracker shipmentTracker) {
        this.orderRepository = orderRepository;
        this.erpGateway = erpGateway;
        this.taxGateway = taxGateway;
        this.clockGateway = clockGateway;
        this.couponService = couponService;
        this.idempotencyKeyStore = idempotencyKeyStore;
        this.outboxStore = outboxStore;
        this.paymentGateway = paymentGateway;
        this.carrierGateway = carrierGateway;
        this.shipmentTracker = shipmentTracker;
    }

    @Transactional
    public PlaceOrderResponse placeOrder(PlaceOrderRequest request, CurrentUser user) {
        return placeOrder(request, user, null);
    }

    /**
     * Places the order and, when the request carried an {@code Idempotency-Key}, records the response
     * under that key in the same transaction: either both the order and the key row commit, or
     * neither does. The {@link OrderPlaced} outbox event is written in that transaction too.
     */
    @Transactional
    public PlaceOrderResponse placeOrder(PlaceOrderRequest request, CurrentUser user, IdempotencyKeyStore.Claim claim) {
        var sku = request.getSku();
        var quantity = request.getQuantity();
        var couponCode = request.getCouponCode();
        // With a shipping address, its country is the tax country and the top-level one is ignored.
        var shippingAddress = request.getShippingAddress() == null ? null : request.getShippingAddress().trimmed();
        var country = shippingAddress != null ? shippingAddress.getCountry() : request.getCountry();
        var countryField = shippingAddress != null ? "shippingAddress.country" : "country";

        var orderTimestamp = clockGateway.getCurrentTime();

        var now = LocalDateTime.ofInstant(orderTimestamp, ZoneId.of("UTC"));
        var currentMonthDay = MonthDay.from(now);

        if (currentMonthDay.equals(YEAR_END_RESTRICTED_MONTH_DAY)) {
            var currentTime = now.toLocalTime();

            if (!currentTime.isBefore(YEAR_END_RESTRICTED_TIME_START)) {
                throw new ValidationException("Orders cannot be placed between 23:59 and 00:00 on December 31st");
            }
        }

        var product = getProduct(sku);
        requireInStock(product, quantity);
        var unitPrice = product.getPrice();
        var promotion = erpGateway.getPromotionDetails();
        var promotionFactor = promotion.isPromotionActive() ? promotion.getDiscount() : BigDecimal.ONE;
        var basePrice = unitPrice.multiply(BigDecimal.valueOf(quantity));
        var promotedPrice = basePrice.multiply(promotionFactor);

        var discountRate = couponService.getDiscount(couponCode);
        var discountAmount = promotedPrice.multiply(discountRate);
        var subtotalPrice = promotedPrice.subtract(discountAmount);

        var taxRate = getTaxRate(country, countryField);
        var taxAmount = subtotalPrice.multiply(taxRate);
        var totalPrice = subtotalPrice.add(taxAmount);

        var appliedCouponCode = discountRate.compareTo(BigDecimal.ZERO) > 0 ? couponCode : null;

        var orderNumber = generateOrderNumber();

        var order = new Order(orderNumber, orderTimestamp, country,
                sku, quantity, roundMoney(unitPrice), roundMoney(basePrice),
                roundRate(discountRate), roundMoney(discountAmount), roundMoney(subtotalPrice),
                roundRate(taxRate), roundMoney(taxAmount), roundMoney(totalPrice), OrderStatus.PLACED,
                appliedCouponCode, user.subject(), user.username());
        if (shippingAddress != null) {
            order.setShippingAddress(toAddress(shippingAddress));
        }

        var response = new PlaceOrderResponse();
        response.setOrderNumber(orderNumber);

        // The key row goes in first: a concurrent first use of the same key then fails on its unique
        // index before it touches the coupon, and its transaction rolls back with nothing changed.
        if (claim != null) {
            idempotencyKeyStore.saveResponse(claim, PLACE_ORDER_STATUS, response);
        }

        // Increment next: a rejected increment leaves no order behind.
        if (appliedCouponCode != null) {
            couponService.incrementUsageCount(appliedCouponCode);
        }

        // Last, once every check that can refuse the order has passed, and before the order is stored:
        // a payment is never taken for an order that is not placed (UC-001 BR-13).
        order.setPaymentReference(takePayment(order.getTotalPrice(), request.getPaymentToken()));

        orderRepository.save(order);

        // Transactional outbox: the event row commits or rolls back with the order, so a relay can
        // publish it later without a dual write (see core/outbox).
        outboxStore.append(OrderPlaced.AGGREGATE_TYPE, orderNumber, OrderPlaced.EVENT_TYPE,
                new OrderPlaced(orderNumber, sku, quantity, order.getTotalPrice(), orderTimestamp));

        return response;
    }

    /** Takes the order's total and returns the provider's payment reference. */
    private String takePayment(BigDecimal totalPrice, String paymentToken) {
        // Nothing to pay for a free order (a full discount), so the provider is not asked to take 0.00.
        if (totalPrice.signum() <= 0) {
            return null;
        }
        var token = paymentToken == null || paymentToken.isBlank() ? DEFAULT_PAYMENT_TOKEN : paymentToken;
        var payment = paymentGateway.pay(totalPrice, token);
        if (!payment.approved()) {
            // Rolls back the coupon use and the idempotency key with it: no order is placed.
            throw new ValidationException(PAYMENT_DECLINED);
        }
        return payment.getPaymentReference();
    }

    // Intermediate amounts stay exact; each value is rounded exactly once, here, to the scale of the
    // column it is persisted in (NUMERIC(10,2) for money, NUMERIC(5,4) for rates).
    private static BigDecimal roundMoney(BigDecimal value) {
        return value.setScale(MONEY_SCALE, RoundingMode.HALF_UP);
    }

    private static BigDecimal roundRate(BigDecimal value) {
        return value.setScale(RATE_SCALE, RoundingMode.HALF_UP);
    }

    private ErpProductDetailsResponse getProduct(String sku) {
        var productDetails = erpGateway.getProductDetails(sku);
        if (productDetails.isEmpty()) {
            throw new ValidationException("sku", "Product does not exist for SKU: " + sku);
        }

        return productDetails.get();
    }

    private static void requireInStock(ErpProductDetailsResponse product, int quantity) {
        // A null stock means the ERP does not say, so nothing is rejected on it.
        var availableQuantity = product.getAvailableQuantity();
        if (availableQuantity == null) {
            return;
        }

        var inStock = Math.max(0, availableQuantity);
        if (quantity > inStock) {
            var units = inStock == 1 ? "unit is" : "units are";
            throw new ValidationException("quantity", "Only " + inStock + " " + units + " in stock");
        }
    }

    private BigDecimal getTaxRate(String country, String countryField) {
        var countryDetails = taxGateway.getTaxDetails(country);
        if (countryDetails.isEmpty()) {
            throw new ValidationException(countryField, "Country does not exist: " + country);
        }

        return countryDetails.get().getTaxRate();
    }

    /**
     * Hands a placed order to the carrier and keeps the shipment's tracking number (UC-012). The carrier
     * is asked before the order changes, so when it cannot answer the order stays PLACED and the admin
     * can try again. An order that cannot be stored as shipped -- it was cancelled or shipped while the
     * carrier was asked (the version check), or the save failed -- leaves no shipment behind.
     */
    public void shipOrder(String orderNumber) {
        var order = findOrder(orderNumber);

        if (order.getStatus() != OrderStatus.PLACED) {
            throw new ValidationException("Order cannot be shipped in its current status");
        }

        var shipment = carrierGateway.createShipment(orderNumber);

        var trackingNumber = shipment.getTrackingNumber();

        order.setTrackingNumber(trackingNumber);
        order.setStatus(OrderStatus.SHIPPED);
        try {
            orderRepository.save(order);
        } catch (RuntimeException e) {
            releaseShipment(orderNumber, trackingNumber);
            throw e;
        }
    }

    // A shipment that no shipped order points to is cancelled at the carrier. A concurrent ship of the
    // same order gets the same shipment under the same Idempotency-Key, so one that was stored is kept.
    // Never throws: the caller reports why the order was not stored.
    private void releaseShipment(String orderNumber, String trackingNumber) {
        try {
            orderRepository.releaseUnlessShippedWith(orderNumber, trackingNumber,
                    () -> cancelShipment(orderNumber, trackingNumber));
        } catch (RuntimeException e) {
            log.error("Could not release the carrier shipment {} of order {}; it may still be active",
                    trackingNumber, orderNumber, e);
        }
    }

    // A failure is only logged, so the version still moves on: a cancel that timed out may have happened.
    private void cancelShipment(String orderNumber, String trackingNumber) {
        try {
            carrierGateway.cancelShipment(trackingNumber);
        } catch (RuntimeException e) {
            log.error("Could not cancel the carrier shipment {} of order {}; it may still be active",
                    trackingNumber, orderNumber, e);
        }
    }

    public void deliverOrder(String orderNumber) {
        var order = findOrder(orderNumber);

        if (order.getStatus() != OrderStatus.PLACED) {
            throw new ValidationException("Order cannot be delivered in its current status");
        }

        order.setStatus(OrderStatus.DELIVERED);
        orderRepository.save(order);
    }

    public void cancelOrder(String orderNumber, CurrentUser user) {
        var now = LocalDateTime.ofInstant(clockGateway.getCurrentTime(), ZoneId.of("UTC"));
        var currentMonthDay = MonthDay.from(now);

        if (currentMonthDay.equals(YEAR_END_RESTRICTED_MONTH_DAY)) {
            var currentTime = now.toLocalTime();
            var cancelBlackoutStart = LocalTime.of(22, 0);
            var cancelBlackoutEnd = LocalTime.of(22, 30);

            if (!currentTime.isBefore(cancelBlackoutStart) && !currentTime.isAfter(cancelBlackoutEnd)) {
                throw new ValidationException("Order cancellation is not allowed on December 31st between 22:00 and 22:30");
            }
        }

        var order = findAccessibleOrder(orderNumber, user);

        if (order.getStatus() == OrderStatus.CANCELLED) {
            throw new ValidationException("Order has already been cancelled");
        }

        if (order.getStatus() != OrderStatus.PLACED) {
            throw new ValidationException("Order cannot be cancelled in its current status");
        }

        order.setStatus(OrderStatus.CANCELLED);
        orderRepository.save(order);
    }

    public RecallSkuResponse recallSku(String sku) {
        if (sku == null || sku.trim().isEmpty()) {
            throw new ValidationException("sku", "SKU must not be empty");
        }

        var orders = orderRepository.findBySku(sku);

        var cancelledCount = 0;
        for (var order : orders) {
            if (order.getStatus() == OrderStatus.PLACED) {
                order.setStatus(OrderStatus.CANCELLED);
                orderRepository.save(order);
                cancelledCount++;
            }
        }

        var response = new RecallSkuResponse();
        response.setSku(sku);
        response.setCancelledCount(cancelledCount);
        return response;
    }

    /** The usernames that have placed an order, distinct, A to Z: the choices of the admin customer filter. */
    @Transactional(readOnly = true)
    public List<String> browseCustomers() {
        return orderRepository.findDistinctOwnerNames();
    }

    /**
     * One page of order history. A customer sees only their own orders; an admin sees everyone's,
     * optionally narrowed to one customer (by username, exact match). {@code customerFilter} is
     * ignored for a customer. Either filter blank means no filter.
     */
    @Transactional(readOnly = true)
    public BrowseOrderHistoryResponse browseOrderHistory(String orderNumberFilter, String customerFilter,
                                                         Integer page, Integer size, CurrentUser user) {
        var pageSpec = PageSpec.of(page, size);
        var orderNumber = trimToNull(orderNumberFilter);
        var customer = user.admin() ? trimToNull(customerFilter) : null;

        var totalElements = countOrders(user, customer, orderNumber);

        List<Order> orders = List.of();
        if (pageSpec.reaches(totalElements)) {
            orders = findOrderPage(user, customer, orderNumber, pageSpec.toPageable());
        }

        var items = orders.stream()
                .map(order -> {
                    var item = new BrowseOrderHistoryResponse.BrowseOrderHistoryItemResponse();
                    item.setOrderNumber(order.getOrderNumber());
                    item.setOrderTimestamp(order.getOrderTimestamp());
                    item.setSku(order.getSku());
                    item.setCountry(order.getCountry());
                    item.setQuantity(order.getQuantity());
                    item.setTotalPrice(order.getTotalPrice());
                    item.setStatus(order.getStatus());
                    item.setAppliedCouponCode(order.getAppliedCouponCode());
                    item.setCustomer(order.getOwnerName());
                    return item;
                })
                .toList();

        var result = new BrowseOrderHistoryResponse();
        result.setOrders(items);
        result.setPage(pageSpec.page());
        result.setSize(pageSpec.size());
        result.setTotalElements(totalElements);
        result.setTotalPages(pageSpec.totalPages(totalElements));
        return result;
    }

    private long countOrders(CurrentUser user, String customer, String orderNumber) {
        if (!user.admin()) {
            return orderNumber != null
                    ? orderRepository.countByOwnerAndOrderNumberContaining(user.subject(), orderNumber)
                    : orderRepository.countByOwner(user.subject());
        }
        if (customer != null) {
            return orderNumber != null
                    ? orderRepository.countByOwnerNameAndOrderNumberContaining(customer, orderNumber)
                    : orderRepository.countByOwnerName(customer);
        }
        return orderNumber != null ? orderRepository.countByOrderNumberContaining(orderNumber) : orderRepository.count();
    }

    private List<Order> findOrderPage(CurrentUser user, String customer, String orderNumber, Pageable pageable) {
        if (!user.admin()) {
            return orderNumber != null
                    ? orderRepository.findPageByOwnerAndOrderNumberContaining(user.subject(), orderNumber, pageable)
                    : orderRepository.findPageByOwner(user.subject(), pageable);
        }
        if (customer != null) {
            return orderNumber != null
                    ? orderRepository.findPageByOwnerNameAndOrderNumberContaining(customer, orderNumber, pageable)
                    : orderRepository.findPageByOwnerName(customer, pageable);
        }
        return orderNumber != null
                ? orderRepository.findPageByOrderNumberContaining(orderNumber, pageable)
                : orderRepository.findPage(pageable);
    }

    private static String trimToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    public ViewOrderDetailsResponse getOrder(String orderNumber, CurrentUser user) {
        var order = findAccessibleOrder(orderNumber, user);

        var response = new ViewOrderDetailsResponse();
        response.setOrderNumber(orderNumber);
        response.setOrderTimestamp(order.getOrderTimestamp());
        response.setSku(order.getSku());
        response.setQuantity(order.getQuantity());
        response.setUnitPrice(order.getUnitPrice());
        response.setBasePrice(order.getBasePrice());
        response.setDiscountRate(order.getDiscountRate());
        response.setDiscountAmount(order.getDiscountAmount());
        response.setSubtotalPrice(order.getSubtotalPrice());
        response.setTaxRate(order.getTaxRate());
        response.setTaxAmount(order.getTaxAmount());
        response.setTotalPrice(order.getTotalPrice());
        response.setStatus(order.getStatus() == OrderStatus.SHIPPED
                ? shipmentTracker.statusOfShipped(order) : order.getStatus());
        response.setCountry(order.getCountry());
        response.setAppliedCouponCode(order.getAppliedCouponCode());
        response.setShippingAddress(toShippingAddress(order.getShippingAddress()));
        response.setPaymentReference(order.getPaymentReference());
        response.setTrackingNumber(order.getTrackingNumber());

        return response;
    }

    /** Where the order's shipment is now, as the carrier reports it (UC-015). */
    public TrackOrderResponse trackOrder(String orderNumber, CurrentUser user) {
        return shipmentTracker.track(findAccessibleOrder(orderNumber, user));
    }

    /** Any order, for the admin-only actions. */
    private Order findOrder(String orderNumber) {
        if (orderNumber == null || orderNumber.trim().isEmpty()) {
            throw new ValidationException("Order number must not be empty");
        }

        return orderRepository.findByOrderNumber(orderNumber)
                .orElseThrow(() -> new NotExistValidationException("Order " + orderNumber + " does not exist."));
    }

    /** Another customer's order is reported as non-existent, so its existence is not revealed. */
    private Order findAccessibleOrder(String orderNumber, CurrentUser user) {
        return orderRepository.findByOrderNumber(orderNumber)
                .filter(order -> user.admin() || (user.subject() != null && user.subject().equals(order.getOwner())))
                .orElseThrow(() -> new NotExistValidationException("Order " + orderNumber + " does not exist."));
    }

    private static ShippingAddress toShippingAddress(Address address) {
        if (address == null) {
            return null;
        }
        return new ShippingAddress(address.getFirstName(), address.getLastName(), address.getStreet(),
                address.getPostalCode(), address.getCity(), address.getCountry());
    }

    private static Address toAddress(ShippingAddress address) {
        return new Address(address.getFirstName(), address.getLastName(), address.getStreet(),
                address.getPostalCode(), address.getCity(), address.getCountry());
    }

    private String generateOrderNumber() {
        var uuid = UUID.randomUUID().toString().toUpperCase();
        return "ORD-" + uuid;
    }
}
