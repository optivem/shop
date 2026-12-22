package com.mycompany.myshop.backend.core.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;
import org.hibernate.annotations.ColumnDefault;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "orders")
@Getter
@Setter
@ToString
@NoArgsConstructor
public class Order {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Long id;

    @Column(name = "order_number", nullable = false, unique = true)
    private String orderNumber;

    @Column(name = "order_timestamp", nullable = false)
    private Instant orderTimestamp;

    @Column(name = "country", nullable = false)
    @ColumnDefault("'US'")
    private String country;

    @Column(name = "sku", nullable = false)
    private String sku;

    @Column(name = "quantity", nullable = false)
    private int quantity;

    @Column(name = "unit_price", nullable = false, precision = 10, scale = 2)
    private BigDecimal unitPrice;

    @Column(name = "base_price", nullable = false, precision = 10, scale = 2)
    @ColumnDefault("0")
    private BigDecimal basePrice;

    @Column(name = "discount_rate", nullable = false, precision = 5, scale = 4)
    @ColumnDefault("0")
    private BigDecimal discountRate;

    @Column(name = "discount_amount", nullable = false, precision = 10, scale = 2)
    @ColumnDefault("0")
    private BigDecimal discountAmount;

    @Column(name = "subtotal_price", nullable = false, precision = 10, scale = 2)
    @ColumnDefault("0")
    private BigDecimal subtotalPrice;

    @Column(name = "tax_rate", nullable = false, precision = 5, scale = 4)
    @ColumnDefault("0")
    private BigDecimal taxRate;

    @Column(name = "tax_amount", nullable = false, precision = 10, scale = 2)
    @ColumnDefault("0")
    private BigDecimal taxAmount;

    @Column(name = "total_price", nullable = false, precision = 10, scale = 2)
    private BigDecimal totalPrice;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 50)
    private OrderStatus status;

    @Column(name = "applied_coupon_code", nullable = true)
    private String appliedCouponCode;

    /** Token subject of the customer who placed the order; null for orders that predate ownership. */
    @Column(name = "owner", nullable = true)
    private String owner;

    @Column(name = "owner_name", nullable = true)
    private String ownerName;

    /** The payment provider's reference for the payment taken when the order was placed; null for older orders. */
    @Column(name = "payment_reference", nullable = true)
    private String paymentReference;

    /** The carrier's tracking number for the order's shipment; null until the order is shipped. */
    @Column(name = "tracking_number", nullable = true)
    private String trackingNumber;

    /** The address the order was placed with; null for Quick orders (country only) and older orders. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "shipping_address", nullable = true)
    private Address shippingAddress;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    // one arg per persisted orders column — wide list is intrinsic to the entity mapping
    @SuppressWarnings("java:S107")
    public Order(String orderNumber, Instant orderTimestamp, String country,
                 String sku, int quantity, BigDecimal unitPrice, BigDecimal basePrice,
                 BigDecimal discountRate, BigDecimal discountAmount, BigDecimal subtotalPrice,
                 BigDecimal taxRate, BigDecimal taxAmount, BigDecimal totalPrice, OrderStatus status,
                 String appliedCouponCode, String owner, String ownerName) {
        if (orderTimestamp == null) {
            throw new IllegalArgumentException("orderTimestamp cannot be null");
        }
        if (country == null) {
            throw new IllegalArgumentException("country cannot be null");
        }
        if (sku == null) {
            throw new IllegalArgumentException("sku cannot be null");
        }
        if (unitPrice == null) {
            throw new IllegalArgumentException("unitPrice cannot be null");
        }
        if (basePrice == null) {
            throw new IllegalArgumentException("basePrice cannot be null");
        }
        if (discountRate == null) {
            throw new IllegalArgumentException("discountRate cannot be null");
        }
        if (discountAmount == null) {
            throw new IllegalArgumentException("discountAmount cannot be null");
        }
        if (subtotalPrice == null) {
            throw new IllegalArgumentException("subtotalPrice cannot be null");
        }
        if (taxRate == null) {
            throw new IllegalArgumentException("taxRate cannot be null");
        }
        if (taxAmount == null) {
            throw new IllegalArgumentException("taxAmount cannot be null");
        }
        if (totalPrice == null) {
            throw new IllegalArgumentException("totalPrice cannot be null");
        }
        if (status == null) {
            throw new IllegalArgumentException("status cannot be null");
        }

        this.orderNumber = orderNumber;
        this.orderTimestamp = orderTimestamp;
        this.country = country;
        this.sku = sku;
        this.quantity = quantity;
        this.unitPrice = unitPrice;
        this.basePrice = basePrice;
        this.discountRate = discountRate;
        this.discountAmount = discountAmount;
        this.subtotalPrice = subtotalPrice;
        this.taxRate = taxRate;
        this.taxAmount = taxAmount;
        this.totalPrice = totalPrice;
        this.status = status;
        this.appliedCouponCode = appliedCouponCode;
        this.owner = owner;
        this.ownerName = ownerName;
    }

    /**
     * Identity is the database id, so an entity stays equal to itself before and after it is persisted
     * and across Hibernate proxies; two unsaved entities are never equal. The hash code is constant per
     * class so it does not change when the id is assigned on save.
     */
    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof Order that)) {
            return false;
        }
        return id != null && id.equals(that.id);
    }

    @Override
    public int hashCode() {
        return Order.class.hashCode();
    }
}
