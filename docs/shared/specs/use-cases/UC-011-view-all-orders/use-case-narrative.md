---
id: UC-011
title: Browse Order History
---

# UC-011 Browse Order History

**Primary actor:** Admin
**Secondary actors:** none

## Main Success Scenario
1. The admin opens All orders from the admin area (Admin › All orders). It is the same order list that customers see as My orders.
2. The system checks that the user is signed in and is an admin ([BR-5](business-rules.md)).
3. The system shows every customer's orders, newest first. Each order shows the customer who placed it. The customer filter is set to "All customers" ([BR-1, BR-2](business-rules.md)).
4. The admin narrows the list: picks one customer and/or enters part of an order number.
5. The system shows only the orders that match every chosen filter ([BR-3, BR-4](business-rules.md)).
6. The admin opens an order's details (UC-002 View Order), for example to ship it (UC-012 Ship Order).

Steps 4 and 5 can repeat, in any order, until the admin finds the order.

## Extensions
- 2a. The user is not signed in:
    - The system asks the user to sign in. The use case ends.
- 2b. The user is a customer, not an admin:
    - The system shows only the customer's own orders, without the customer of each order and without the customer filter ([BR-5](business-rules.md)). The use case continues as UC-002 View Order.
- 5a. No order matches the chosen filters:
    - The system tells the admin no orders were found.
    - The admin sets the customer filter back to "All customers" and clears the order number. Resume at step 3.

## Dependencies

What this use case's acceptance tests run to set a scenario up (Given) and to check its outcome (Then) ([how these are derived](../README.md#dependencies)).

- **Use cases (Given):** [UC-013 Register Customer](../UC-013-create-customer/use-case-narrative.md) (a new customer's orders), [UC-014 Create Admin](../UC-014-create-admin/use-case-narrative.md), [UC-004 Publish Coupon](../UC-004-publish-coupon/use-case-narrative.md), [UC-001 Place Order](../UC-001-place-order/use-case-narrative.md)
- **Use cases (Then):** none
- **External systems (stubbed):** ERP, Tax, Clock

## Acceptance criteria

See [acceptance-criteria.md](acceptance-criteria.md).
