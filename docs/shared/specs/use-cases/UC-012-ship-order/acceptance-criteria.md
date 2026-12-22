---
id: UC-012
title: Ship Order
status: implemented
---

# UC-012 Ship Order — Acceptance criteria

Narrative: [use-case-narrative.md](use-case-narrative.md). Business rules: [business-rules.md](business-rules.md).

Tags: each `@UC-012.N` stands for one criterion.

- `@UC-012.1` checks Ship Order ([BR-1](business-rules.md)).
- `@UC-012.2` to `@UC-012.6` and `@UC-012.8` check delivery by hand: an admin can still mark a placed order delivered (Deliver Order, `POST /api/orders/{orderNumber}/deliver`), without the Carrier. The tags stay while that endpoint exists. `@UC-012.2`: Deliver Order is offered only while the order is placed. `@UC-012.3`: Deliver Order is for admins only, on any customer's order.
- `@UC-012.7` checks the "order delivered" email ([BR-6](business-rules.md)).

A tag that checks what happens when delivery by hand is refused is also tagged `@narrative-<step><letter>`, for the matching extension of the narrative.

```gherkin
Feature: Ship Order

Background:
  Given a customer has placed an order with status PLACED
  And the user is logged in as an admin

@UC-012.1
Scenario: Should be shipped with the Carrier's tracking number
  When the admin ships the order
  Then the order is shipped successfully
  And the order status is SHIPPED
  And the order has the Carrier's tracking number

@UC-012.8
Scenario: Should have delivered status when delivered
  When the admin delivers the order
  Then the order is delivered successfully
  And the admin is told "Order has been delivered successfully"
  And the order status is DELIVERED

@UC-012.2
Scenario: Should offer to deliver a placed order
  When the admin opens the details of the order
  Then the order details offer Deliver Order

@UC-012.2
Scenario: Should offer neither deliver nor cancel once the order is delivered
  Given the admin has delivered the order
  When the admin opens the details of the order
  Then the order details do not offer Deliver Order
  And the order details do not offer Cancel Order

@UC-012.3
Scenario: Admin should be able to deliver any customer's order
  Given customer B has placed order ORD-2001 with status PLACED
  When the admin delivers order ORD-2001
  Then the order is delivered successfully
  And order ORD-2001 has status DELIVERED

@UC-012.3
Scenario: Customer should not be offered Deliver Order
  Given the user is logged in as the customer who placed the order
  When the user opens the details of the order
  Then the order details do not offer Deliver Order

@UC-012.4 @narrative-2a
Scenario: Customer should not be able to deliver an order
  Given the user is logged in as the customer who placed the order
  When the user delivers the order
  Then the delivery is rejected
  And the user is told "You do not have permission to perform this action"
  And the order status is PLACED

@UC-012.5 @narrative-3a
Scenario: Should not deliver an order that does not exist
  When the admin delivers order NON-EXISTENT-ORDER-99999
  Then the delivery is rejected
  And the admin is told "Order NON-EXISTENT-ORDER-99999 does not exist."

@UC-012.6 @narrative-4a
Scenario Outline: Should not deliver an order that is not placed
  Given the order has status <status>
  When the admin delivers the order
  Then the delivery is rejected
  And the admin is told "Order cannot be delivered in its current status"
  And the order status is <status>

  Examples:
    | status    |
    | CANCELLED |
    | DELIVERED |

@UC-012.7
Scenario: Should email the customer when the order is delivered
  When the admin delivers the order
  Then the order is delivered successfully
  And the customer is sent an "order delivered" email
```
