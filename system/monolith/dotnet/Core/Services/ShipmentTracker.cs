using Microsoft.EntityFrameworkCore;
using MyCompany.MyShop.Monolith.Core.Dtos;
using MyCompany.MyShop.Monolith.Core.Dtos.External;
using MyCompany.MyShop.Monolith.Core.Entities;
using MyCompany.MyShop.Monolith.Core.Exceptions;
using MyCompany.MyShop.Monolith.Core.Services.External;
using MyCompany.MyShop.Monolith.Data;

namespace MyCompany.MyShop.Monolith.Core.Services;

/// <summary>
/// Asks the carrier where a shipped order is, whenever the order is viewed or tracked, and moves the order to
/// DELIVERED once the carrier reports the delivery (UC-015).
/// </summary>
public class ShipmentTracker
{
    private readonly AppDbContext _dbContext;
    private readonly CarrierGateway _carrierGateway;
    private readonly ILogger<ShipmentTracker> _logger;

    public ShipmentTracker(AppDbContext dbContext, CarrierGateway carrierGateway, ILogger<ShipmentTracker> logger)
    {
        _dbContext = dbContext;
        _carrierGateway = carrierGateway;
        _logger = logger;
    }

    /// <summary>
    /// Where the order's shipment is. An order that was never shipped has none, and neither has one that an admin
    /// marked delivered by hand. The carrier not answering is a <see cref="CarrierUnavailableException"/>.
    /// </summary>
    public async Task<TrackOrderResponse> TrackAsync(Order order)
    {
        if (order.TrackingNumber == null || order.Status is not (OrderStatus.SHIPPED or OrderStatus.DELIVERED))
        {
            throw new ValidationException("Order has no shipment to track");
        }

        return new TrackOrderResponse
        {
            TrackingNumber = order.TrackingNumber,
            Status = order.Status == OrderStatus.DELIVERED ? CarrierShipmentStatus.DELIVERED : await PollCarrierAsync(order)
        };
    }

    /// <summary>
    /// The status to show with the order's details. The order itself is known without the carrier, so when the
    /// carrier does not answer the details still show, with the status as stored.
    /// </summary>
    public async Task<OrderStatus> GetCurrentStatusAsync(Order order)
    {
        if (order.Status != OrderStatus.SHIPPED)
        {
            return order.Status;
        }

        try
        {
            return await PollCarrierAsync(order) == CarrierShipmentStatus.DELIVERED ? OrderStatus.DELIVERED : OrderStatus.SHIPPED;
        }
        catch (CarrierUnavailableException e)
        {
            _logger.LogWarning(e, "Order {OrderNumber}: the carrier is unavailable, showing the stored status", order.OrderNumber);
            return order.Status;
        }
    }

    private async Task<CarrierShipmentStatus> PollCarrierAsync(Order order)
    {
        var shipment = await _carrierGateway.GetShipmentAsync(order.TrackingNumber!);
        if (shipment.Status == CarrierShipmentStatus.DELIVERED)
        {
            // One conditional UPDATE instead of read-then-save: two views of the same order can both learn of the
            // delivery, and neither may fail on the version check. No row updated means the other view recorded it
            // first: the answer is the same. It still moves the version on, so a write that read the order before
            // the delivery conflicts as usual.
            await _dbContext.Orders
                .Where(o => o.OrderNumber == order.OrderNumber && o.Status == OrderStatus.SHIPPED)
                .ExecuteUpdateAsync(s => s
                    .SetProperty(o => o.Status, OrderStatus.DELIVERED)
                    .SetProperty(o => o.Version, o => o.Version + 1));
        }

        return shipment.Status!.Value;
    }
}
