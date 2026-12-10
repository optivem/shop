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
