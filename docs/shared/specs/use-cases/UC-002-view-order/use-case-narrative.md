---
id: UC-002
title: View Order
---

# UC-002 View Order

**Primary actor:** Customer
**Secondary actors:** none

## Main Success Scenario
1. The customer opens My orders. Signing in is required.
2. The system shows the customer's own orders, newest first, one page at a time ([BR-1](business-rules.md), [BR-3](business-rules.md), [BR-6](business-rules.md)).
3. The customer types part of an order number to narrow the list.
4. The system shows only the customer's orders whose number contains that text ([BR-2](business-rules.md)).
5. The customer opens one of the orders.
6. The system shows the order details: the product, quantity, country, every step of the price, the applied coupon, the status and, once the order is shipped, its tracking number ([BR-4](business-rules.md), [BR-5](business-rules.md)).
7. From the order details the customer can cancel the order (UC-003 Cancel Order), track a shipped order (UC-015 Track Order) or go back to My orders.

Steps 3 and 4 are optional and can repeat.

## Extensions
- 1a. The user is not signed in:
    - The system tells the user authentication is required. The use case ends.
- 2a. The requested page is below 1, or the page size is not between 1 and 100:
    - The system rejects the request and says which value is wrong. Resume at step 1.
- 4a. No order of the customer matches:
    - The system tells the customer no orders were found. Resume at step 3.
- 5a. The order does not exist, or it belongs to another customer:
    - The system tells the customer the order does not exist. The use case ends.
- 5b. The visitor opens a link to an order's details while not signed in:
    - The system asks the visitor to sign in. After signing in, the customer comes back to that order's details. Resume at step 6.

## Dependencies

What this use case's acceptance tests run to set a scenario up (Given) and to check its outcome (Then) ([how these are derived](../README.md#dependencies)).

- **Use cases (Given):** [UC-013 Register Customer](../UC-013-create-customer/use-case-narrative.md) (a new customer's order history), [UC-014 Create Admin](../UC-014-create-admin/use-case-narrative.md), [UC-004 Publish Coupon](../UC-004-publish-coupon/use-case-narrative.md), [UC-001 Place Order](../UC-001-place-order/use-case-narrative.md), [UC-003 Cancel Order](../UC-003-cancel-order/use-case-narrative.md) (a cancelled order), [UC-012 Ship Order](../UC-012-ship-order/use-case-narrative.md) (a delivered order)
- **Use cases (Then):** none
- **External systems (stubbed):** ERP, Tax, Clock

## Acceptance criteria

See [acceptance-criteria.md](acceptance-criteria.md).
