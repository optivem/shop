---
id: UC-016
title: Browse Customers
---

# UC-016 Browse Customers

**Primary actor:** Admin
**Secondary actors:** none

## Main Success Scenario
1. The admin asks for the customers who have placed orders. In the UI this is the customer filter of All orders (UC-011 Browse Order History); the API offers it as a list of its own.
2. The system checks that the user is an admin.
3. The system lists each customer who has placed at least one order, once, from A to Z ([BR-1](business-rules.md)).

## Extensions
- 2a. The user is a customer:
    - The system tells the user they don't have permission. The use case ends ([BR-2](business-rules.md)).
- 2b. The visitor is not signed in:
    - The system asks the visitor to sign in. The use case ends ([BR-3](business-rules.md)).

## Dependencies

What this use case's acceptance tests run to set a scenario up (Given) and to check its outcome (Then) ([how these are derived](../README.md#dependencies)).

- **Use cases (Given):** [UC-014 Create Admin](../UC-014-create-admin/use-case-narrative.md), [UC-001 Place Order](../UC-001-place-order/use-case-narrative.md) (the orders the customers placed)
- **Use cases (Then):** none
- **External systems (stubbed):** ERP, Tax

## Acceptance criteria

See [acceptance-criteria.md](acceptance-criteria.md).
