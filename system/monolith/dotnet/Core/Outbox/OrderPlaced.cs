namespace MyCompany.MyShop.Monolith.Core.Outbox;

/// <summary>
/// The event a placed order writes to the outbox. It carries what a downstream consumer needs without reading the
/// orders table: which order, what was bought, what it cost and when. <c>TotalPrice</c> is the stored (rounded) total.
/// </summary>
public sealed record OrderPlaced(string OrderNumber, string Sku, int Quantity, decimal TotalPrice, DateTime PlacedAt)
{
    public const string EventType = "OrderPlaced";
    public const string AggregateType = "Order";
}
