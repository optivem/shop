---
id: UC-012
title: Ship Order
status: implemented
---

# UC-012 Ship Order — Acceptance criteria

Narrative: [use-case-narrative.md](use-case-narrative.md). Business rules: [business-rules.md](business-rules.md).

Tags: each `@UC-012.N` stands for one criterion.

- `@UC-012.1` checks Ship Order ([BR-1](business-rules.md)).
- `@UC-012.9` ([BR-2](business-rules.md)): only a placed order can be shipped, and only its details offer Ship Order. `@UC-012.10` ([BR-3](business-rules.md)): Ship Order is for admins only, on any customer's order. `@UC-012.11` ([BR-4](business-rules.md)): when the Carrier can't be reached, the order stays placed with no tracking number. `@UC-012.12` ([BR-5](business-rules.md)): a shipped order offers neither Ship Order nor Cancel Order. `@UC-012.13`: an order that does not exist cannot be shipped.
- `@UC-012.2` to `@UC-012.6` and `@UC-012.8` check delivery by hand: an admin can still mark a placed order delivered (Deliver Order, `POST /api/orders/{orderNumber}/deliver`), without the Carrier. The tags stay while that endpoint exists. `@UC-012.2`: Deliver Order is offered only while the order is placed. `@UC-012.3`: Deliver Order is for admins only, on any customer's order.
- `@UC-012.7` checks the "order delivered" email ([BR-6](business-rules.md)).

A tag that checks what happens when shipping or delivery by hand is refused is also tagged `@narrative-<step><letter>`, for the matching extension of the narrative.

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

@UC-012.9
Scenario: Should offer to ship a placed order
  When the admin opens the details of the order
  Then the order details offer Ship Order

@UC-012.9
Scenario Outline: Should not offer to ship an order that is not placed
  Given the order has status <status>
  When the admin opens the details of the order
  Then the order details do not offer Ship Order

  Examples:
    | status    |
    | CANCELLED |
    | DELIVERED |

@UC-012.9 @narrative-4a
Scenario Outline: Should not ship an order that is not placed
  Given the order has status <status>
  When the admin ships the order
  Then the shipment is rejected
  And the admin is told "Order cannot be shipped in its current status"
  And the order status is <status>

  Examples:
    | status    |
    | CANCELLED |
    | SHIPPED   |
    | DELIVERED |

@UC-012.10
Scenario: Admin should be able to ship any customer's order
  Given customer B has placed order ORD-2001 with status PLACED
  When the admin ships order ORD-2001
  Then the order is shipped successfully
  And order ORD-2001 has status SHIPPED
  And order ORD-2001 has the Carrier's tracking number

@UC-012.10
Scenario: Customer should not be offered Ship Order
  Given the user is logged in as the customer who placed the order
  When the user opens the details of the order
  Then the order details do not offer Ship Order

@UC-012.10 @narrative-2a
Scenario: Customer should not be able to ship an order
  Given the user is logged in as the customer who placed the order
  When the user ships the order
  Then the shipment is rejected
  And the user is told "You do not have permission to perform this action"
  And the order status is PLACED

@UC-012.11 @narrative-5a
Scenario: Should keep the order placed when the Carrier is unavailable
  Given the Carrier is unavailable
  When the admin ships the order
  Then the shipment is rejected
  And the admin is told "Shipping is temporarily unavailable"
  And the order status is PLACED
  And the order has no tracking number

@UC-012.12
Scenario: Should offer neither ship nor cancel once the order is shipped
  Given the admin has shipped the order
  When the admin opens the details of the order
  Then the order details do not offer Ship Order
  And the order details do not offer Cancel Order

@UC-012.13 @narrative-3a
Scenario: Should not ship an order that does not exist
  When the admin ships order NON-EXISTENT-ORDER-99999
  Then the shipment is rejected
  And the admin is told "Order NON-EXISTENT-ORDER-99999 does not exist."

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
