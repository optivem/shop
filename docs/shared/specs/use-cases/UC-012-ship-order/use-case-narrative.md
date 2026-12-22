---
id: UC-012
title: Ship Order
---

# UC-012 Ship Order

**Primary actor:** Admin
**Secondary actors:** Carrier, Email

## Main Success Scenario
1. The admin opens the details of a customer's order (from UC-011 Browse Order History) and chooses Ship Order. The option is offered only to an admin ([BR-3](business-rules.md)) and only while the order is placed ([BR-2](business-rules.md)).
2. The system checks that the user is an admin ([BR-3](business-rules.md)).
3. The system finds the order.
4. The system checks that the order is placed ([BR-2](business-rules.md)).
5. The system asks the Carrier to create a shipment for the order's shipping address, and gets the shipment's tracking number ([BR-4](business-rules.md)).
6. The system sets the order's status to SHIPPED and keeps the tracking number with the order ([BR-1](business-rules.md)).
7. The system tells the admin the order has been shipped and shows the order with status SHIPPED and its tracking number, without the Ship Order and Cancel Order options ([BR-5](business-rules.md)).

The order becomes DELIVERED later, when the Carrier reports the delivery (UC-015 Track Order). When it does, the system sends the customer an "order delivered" email ([BR-6](business-rules.md)).

## Extensions
- 2a. The user is a customer:
    - The system tells the user they don't have permission. The use case ends.
- 3a. The order does not exist:
    - The system tells the admin the order does not exist. The use case ends.
- 4a. The order is not placed (it is already cancelled, shipped or delivered):
    - The system tells the admin the order cannot be shipped in its current status. The use case ends.
- 5a. The Carrier is unavailable:
    - The system tells the admin the shipment can't be created right now. The order stays PLACED, so the admin can try again. The use case ends.

## Notes
- An admin can also mark a placed order delivered by hand (Deliver Order, `POST /api/orders/{orderNumber}/deliver`), without the Carrier. Its acceptance criteria are kept with this use case while that endpoint exists.
- `backend-clean-java` also has an admin-only bulk variant, `POST /api/admin/orders/sweep-deliveries?olderThanDays=N`. It delivers every PLACED order placed before the Clock's current time minus N days (default 7; N must be at least 1, otherwise "olderThanDays must be at least 1") and answers with the cutoff time and the number of orders delivered. It has no UI and no system test, and the other backends don't have it, so it is not part of this use case's acceptance criteria.

## Dependencies

What this use case's acceptance tests run to set a scenario up (Given) and to check its outcome (Then) ([how these are derived](../README.md#dependencies)).

- **Use cases (Given):** [UC-014 Create Admin](../UC-014-create-admin/use-case-narrative.md), [UC-004 Publish Coupon](../UC-004-publish-coupon/use-case-narrative.md), [UC-001 Place Order](../UC-001-place-order/use-case-narrative.md), [UC-003 Cancel Order](../UC-003-cancel-order/use-case-narrative.md) (an order already cancelled), [UC-012 Ship Order](../UC-012-ship-order/use-case-narrative.md) (an order already shipped)
- **Use cases (Then):** [UC-002 View Order](../UC-002-view-order/use-case-narrative.md) (the order's status)
- **External systems (stubbed):** ERP, Tax, Carrier, Email

## Acceptance criteria

See [acceptance-criteria.md](acceptance-criteria.md).
