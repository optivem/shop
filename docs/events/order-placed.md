# OrderPlaced event

The event shop publishes when an order has been placed. The Notification external system consumes it to send the "order placed" email.

| Property | Value |
| --- | --- |
| Topic | `order-placed` |
| Message key | the order number (so all events of one order land on one partition, in order) |
| Value | JSON, UTF-8, `Content-Type: application/json` |
| Schema | [`order-placed.schema.json`](order-placed.schema.json) (JSON Schema 2020-12) |
| Delivery | at least once: consumers deduplicate on `eventId` |

## Payload

| Field | Type | Description |
| --- | --- | --- |
| `eventId` | string (UUID) | Unique id of this event. A redelivered event keeps its id. |
| `eventType` | string | Always `OrderPlaced`. |
| `occurredAt` | string (ISO-8601, UTC) | When the order was placed, e.g. `2026-12-10T09:30:00Z`. |
| `orderNumber` | string | The placed order's number, as returned by place order. |

Example:

```json
{
  "eventId": "6f1c2b9e-3d4a-4c5b-9e8f-1a2b3c4d5e6f",
  "eventType": "OrderPlaced",
  "occurredAt": "2026-12-10T09:30:00Z",
  "orderNumber": "ORD-1001"
}
```

The payload is deliberately minimal: it carries what every consumer needs to look the order up. A field is added when a consumer needs it. Adding an optional field is backward compatible (consumers ignore unknown fields, the schema allows them); renaming or removing a field is a breaking change and needs a new event type.

## Broker

Every Docker Compose stack (`docker/**/docker-compose.*.yml`) runs a single-node Kafka broker in KRaft mode (no ZooKeeper) as the `kafka` service, reachable inside the stack as `kafka:9092`. It is declared once in [`docker/shared/compose.yml`](../../docker/shared/compose.yml), which the 24 compose files include, checked by [`compose-drift.yml`](../../.github/workflows/compose-drift.yml). It is a container in the stack, so the default pipeline stays at $0.

A stack whose acceptance tests consume `order-placed` adds a host port in its own compose file, the way it adds Keycloak's: an `EXTERNAL` listener advertised as `localhost:<port>`, one port per language and mode so the stacks can run side by side (Java 9191 real, 9192 stub; .NET 9291 real, 9292 stub; TypeScript 9391 real, 9392 stub; monolith and multitier share them). The Java, .NET and TypeScript backends publish through the transactional outbox when `KAFKA_BOOTSTRAP_SERVERS` is set; a stage with no broker (the Cloud Run stages) leaves it unset and registers no Kafka publisher.

## Contract

The Notification system's expectations are a Pact message contract, [`contracts/notification-shop.json`](../../contracts/notification-shop.json) (consumer `notification`, provider `shop`). The consumer-side test runs in each system-test language, in the stub contract suite, with the Pact message mock standing in for the broker:

- Java: `system-test/java/.../latest/contract/orderplaced/OrderPlacedStubContractTest.java`
- .NET: `system-test/dotnet/SystemTests/Latest/ExternalSystemContractTests/OrderPlaced/OrderPlacedStubContractTest.cs`
- TypeScript: `system-test/typescript/tests/latest/contract/orderplaced/order-placed-stub-contract-test.spec.ts`

The contract fixes the field names and types and that `eventType` is `OrderPlaced`; the example values are only examples.
