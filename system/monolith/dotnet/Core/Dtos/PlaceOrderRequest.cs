using System.ComponentModel.DataAnnotations;
using MyCompany.MyShop.Monolith.Core.Dtos.Validation;

namespace MyCompany.MyShop.Monolith.Core.Dtos;

public class PlaceOrderRequest
{
    [Required(ErrorMessage = "SKU must not be empty")]
    public string? Sku { get; set; }

    [Required(ErrorMessage = "Quantity must not be empty")]
    [Range(1, int.MaxValue, ErrorMessage = "Quantity must be positive")]
    public int? Quantity { get; set; }

    /// <summary>The Quick-order tax country; ignored (and not required) when a shipping address is given.</summary>
    [RequiredUnlessShippingAddress(ErrorMessage = "Country must not be empty")]
    public string? Country { get; set; }

    public string? CouponCode { get; set; }

    /// <summary>What the customer pays with, passed to the payment provider unchanged; absent: a default token it approves.</summary>
    public string? PaymentToken { get; set; }

    /// <summary>Optional; when present its country is the tax country and the address is stored with the order.</summary>
    public ShippingAddress? ShippingAddress { get; set; }
}
