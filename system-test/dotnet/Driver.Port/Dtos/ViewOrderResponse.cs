using Common.Domain;

namespace Driver.Port.Dtos;

public class ViewOrderResponse
{
    public required string OrderNumber { get; set; }
    public required DateTime OrderTimestamp { get; set; }
    public required string Sku { get; set; }
    public required int Quantity { get; set; }
    public required decimal UnitPrice { get; set; }
    public required decimal BasePrice { get; set; }
    public required decimal DiscountRate { get; set; }
    public required decimal DiscountAmount { get; set; }
    public required decimal SubtotalPrice { get; set; }
    public required decimal TaxRate { get; set; }
    public required decimal TaxAmount { get; set; }
    public required decimal TotalPrice { get; set; }
    public required OrderStatus Status { get; set; }
    public required string Country { get; set; }
    public string? AppliedCouponCode { get; set; }

    /// <summary>The Payment provider's reference for the order's payment; null for a free order. API only: null on the UI.</summary>
    public string? PaymentReference { get; set; }

    /// <summary>The carrier's tracking number; null until the order is shipped.</summary>
    public string? TrackingNumber { get; set; }

    public ShippingAddress? ShippingAddress { get; set; }

    /// <summary>UI only: whether the order details offer Cancel Order; null on the API.</summary>
    public bool? CancelOffered { get; set; }

    /// <summary>UI only: whether the order details offer Deliver Order; null on the API.</summary>
    public bool? DeliverOffered { get; set; }

    /// <summary>UI only: whether the order details offer Ship Order; null on the API.</summary>
    public bool? ShipOffered { get; set; }
}
