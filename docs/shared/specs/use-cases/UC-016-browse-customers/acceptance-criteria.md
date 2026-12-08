---
id: UC-016
title: Browse Customers
status: planned
---

# UC-016 Browse Customers — Acceptance criteria

Narrative: [use-case-narrative.md](use-case-narrative.md). Business rules: [business-rules.md](business-rules.md).

The scenarios below are already covered by the acceptance tests `BrowseCustomersPositiveTest` and `BrowseCustomersNegativeTest`, which still carry their UC-011 tags (`@UC-011.3`, `@UC-011.5`, `@UC-011.6`, the same scenarios as in [UC-011](../UC-011-view-all-orders/acceptance-criteria.md)). The status stays `planned` so the spec gate does not look for `@UC-016` tags until the tests are retagged.

Tags: `@UC-016.N` for N = 1 to 3 checks business rule BR-N.

```gherkin
Feature: Browse Customers

@UC-016.1
Scenario: Should list each customer who has placed orders once, from A to Z
  Given the user is logged in as an admin
  When the admin asks for the customers who have placed orders
  Then the customers listed are alice, bob, carol, in that order

@UC-016.2
Scenario: Should not let a customer see who the other customers are
  Given the user is logged in as customer "alice"
  When the customer asks for the customers who have placed orders
  Then the request is rejected
  And the user is told "You do not have permission to perform this action"

@UC-016.3 @narrative-2b
Scenario: Should ask an anonymous visitor to sign in before listing the customers
  Given the visitor is not signed in
  When the visitor asks for the customers who have placed orders
  Then the visitor is asked to sign in
```
