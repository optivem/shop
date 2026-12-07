---
id: UC-015
title: Track Order
---

# UC-015 Track Order

**Primary actor:** Customer
**Secondary actors:** Carrier

## Main Success Scenario
1. The customer opens the details of one of their shipped orders (UC-002 View Order) and chooses Track Order. The option is offered only while the order is shipped ([BR-1](business-rules.md)).
2. The system finds the order among the customer's own orders.
3. The system checks that the order is shipped ([BR-1](business-rules.md)).
4. The system asks the Carrier for the shipment's tracking status, using the order's tracking number ([BR-2](business-rules.md)).
5. The system shows the customer the tracking number and the shipment's status ([BR-2](business-rules.md)).

## Extensions
- 2a. The order does not exist, or it belongs to another customer:
    - The system tells the customer the order does not exist. The use case ends.
- 3a. The order is not shipped (it is placed, cancelled or already delivered):
    - The system tells the customer the order has no shipment to track, and shows the order's status. The use case ends.
- 4a. The Carrier reports the shipment as delivered ([BR-3](business-rules.md)):
    - The system sets the order's status to DELIVERED, shows the customer the order as delivered, and goes on at step 5.
- 4b. The Carrier is unavailable:
    - The system tells the customer tracking is temporarily unavailable, and shows the order's tracking number and status as last stored. The order's status does not change. The use case ends.

## Dependencies

What this use case's acceptance tests run to set a scenario up (Given) and to check its outcome (Then) ([how these are derived](../README.md#dependencies)).

- **Use cases (Given):** [UC-014 Create Admin](../UC-014-create-admin/use-case-narrative.md), [UC-004 Publish Coupon](../UC-004-publish-coupon/use-case-narrative.md), [UC-001 Place Order](../UC-001-place-order/use-case-narrative.md), [UC-012 Ship Order](../UC-012-ship-order/use-case-narrative.md) (the shipped order)
- **Use cases (Then):** [UC-002 View Order](../UC-002-view-order/use-case-narrative.md) (the order's status)
- **External systems (stubbed):** ERP, Tax, Carrier (reports the shipment as in transit or delivered)

## Acceptance criteria

See [acceptance-criteria.md](acceptance-criteria.md).
