using System.Text.Json.Serialization;

namespace MyCompany.MyShop.Monolith.Core.Dtos.External;

/// <summary>Where a shipment is, as the carrier reports it.</summary>
[JsonConverter(typeof(JsonStringEnumConverter<CarrierShipmentStatus>))]
public enum CarrierShipmentStatus
{
    IN_TRANSIT,
    DELIVERED
}
