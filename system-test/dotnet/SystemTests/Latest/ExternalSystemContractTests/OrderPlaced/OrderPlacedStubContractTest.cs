using System.Text.Json;
using PactNet;
using PactNet.Matchers;
using Shouldly;

namespace SystemTests.Latest.ExternalSystemContractTests.OrderPlaced;

// Consumer-side Pact message contract for the OrderPlaced event (docs/events/order-placed.md):
// what the Notification system expects shop to publish on the order-placed topic. The Pact
// message mock stands in for the Kafka broker, so the test needs no running stack. The pact
// is written to contracts/notification-shop.json; the shop side verifies it.
public class OrderPlacedStubContractTest
{
    private const string Description = "an OrderPlaced event";
    private const string Topic = "order-placed";
    private const string EventId = "6f1c2b9e-3d4a-4c5b-9e8f-1a2b3c4d5e6f";
    private const string EventType = "OrderPlaced";
    private const string OccurredAt = "2026-12-10T09:30:00Z";
    private const string OrderNumber = "ORD-1001";

    private static readonly JsonSerializerOptions Json = new() { PropertyNamingPolicy = JsonNamingPolicy.CamelCase };

    [Fact]
    public void ShouldReceiveOrderPlacedEventWithTheOrderNumber()
    {
        var pact = Pact.V3("notification", "shop", new PactConfig
            {
                PactDir = ContractsDirectory(),
                DefaultJsonSettings = Json,
            })
            .WithMessageInteractions();

        pact.ExpectsToReceive(Description)
            .WithMetadata("contentType", "application/json")
            .WithMetadata("topic", Topic)
            .WithJsonContent(new
            {
                eventId = Match.Type(EventId),
                eventType = EventType,
                occurredAt = Match.Type(OccurredAt),
                orderNumber = Match.Type(OrderNumber),
            })
            .Verify<OrderPlacedEvent>(orderPlaced =>
            {
                orderPlaced.EventType.ShouldBe(EventType);
                orderPlaced.OrderNumber.ShouldBe(OrderNumber);
                orderPlaced.EventId.ShouldNotBeNullOrWhiteSpace();
                orderPlaced.OccurredAt.ShouldNotBeNullOrWhiteSpace();
            });
    }

    // The repo's contracts/ folder, found by walking up from the test binaries.
    private static string ContractsDirectory()
    {
        for (var dir = new DirectoryInfo(AppContext.BaseDirectory); dir != null; dir = dir.Parent)
        {
            var contracts = Path.Combine(dir.FullName, "contracts");
            if (Directory.Exists(contracts) && Directory.Exists(Path.Combine(dir.FullName, "system-test")))
            {
                return contracts;
            }
        }

        throw new DirectoryNotFoundException($"No contracts/ folder above {AppContext.BaseDirectory}.");
    }

    private sealed record OrderPlacedEvent(string EventId, string EventType, string OccurredAt, string OrderNumber);
}
