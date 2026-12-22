---
id: UC-015
title: Track Order
status: implemented
---

# UC-015 Track Order — Acceptance criteria

Narrative: [use-case-narrative.md](use-case-narrative.md). Business rules: [business-rules.md](business-rules.md).

Tags: `@UC-015.3` checks business rule BR-3.

```gherkin
Feature: Track Order

@UC-015.3
Scenario: The carrier reports delivery
  Given the customer has a shipped order
  When the carrier reports the order as delivered
  Then the order is DELIVERED
```
