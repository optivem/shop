---
id: UC-003
title: Cancel Order
---

# UC-003 Cancel Order

**Primary actor:** Customer (an Admin can cancel any customer's order the same way)
**Secondary actors:** Clock, Email

## Main Success Scenario
1. The customer opens the details of one of their orders (UC-002 View Order) and chooses Cancel Order. The option is offered only while the order is placed ([BR-2](business-rules.md)).
2. The system checks with the Clock that cancellations are being accepted at this time ([BR-3](business-rules.md)).
3. The system finds the order among the orders the user may cancel ([BR-4](business-rules.md)).
4. The system checks that the order has not already been cancelled ([BR-2](business-rules.md)).
5. The system sets the order's status to CANCELLED ([BR-1](business-rules.md)).
6. The system tells the customer the order has been cancelled and shows the order with status CANCELLED, without the Cancel Order option.
7. The system sends the customer an "order cancelled" email ([BR-5](business-rules.md)).

## Extensions
- 2a. It is December 31st between 22:00 and 22:30 (UTC):
    - The system tells the customer cancellation is not allowed at this time. The order keeps its status. The use case ends.
- 3a. The order does not exist, or it belongs to another customer:
    - The system tells the customer the order does not exist. The use case ends.
- 4a. The order has already been cancelled:
    - The system tells the customer the order has already been cancelled. The use case ends.
- 4b. The order has already been delivered:
    - The system tells the customer the order cannot be cancelled in its current status. The use case ends.

## Dependencies

What this use case's acceptance tests run to set a scenario up (Given) and to check its outcome (Then) ([how these are derived](../README.md#dependencies)).

- **Use cases (Given):** [UC-014 Create Admin](../UC-014-create-admin/use-case-narrative.md), [UC-004 Publish Coupon](../UC-004-publish-coupon/use-case-narrative.md), [UC-001 Place Order](../UC-001-place-order/use-case-narrative.md), [UC-003 Cancel Order](../UC-003-cancel-order/use-case-narrative.md) (an order already cancelled), [UC-012 Ship Order](../UC-012-ship-order/use-case-narrative.md) (an order already delivered)
- **Use cases (Then):** [UC-002 View Order](../UC-002-view-order/use-case-narrative.md) (the order's status)
- **External systems (stubbed):** ERP, Tax, Clock, Email

## Acceptance criteria

See [acceptance-criteria.md](acceptance-criteria.md).
