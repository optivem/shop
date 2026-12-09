---
id: UC-004
title: Publish Coupon
---

# UC-004 Publish Coupon

**Primary actor:** Admin
**Secondary actors:** none (the coupon's validity period is checked against the Clock later, when a customer uses the coupon in UC-001 Place Order)

## Main Success Scenario
1. The admin opens Coupon Management and enters a coupon code, a discount rate and, optionally, a valid-from time, a valid-to time and a usage limit.
2. The system checks that the user is an admin.
3. The system validates the code, the discount rate and the usage limit ([BR-1 to BR-3](business-rules.md)).
4. The system checks that no coupon has this code yet.
5. The system stores the coupon with a used count of 0 ([BR-4](business-rules.md)).
6. The system tells the admin the coupon was created, and the coupon appears in the coupon list (UC-005 Browse Coupons).

## Extensions
- 2a. The user is a customer:
    - The system tells the user they don't have permission. The use case ends.
- 3a. The coupon code is missing or blank:
    - The system tells the admin the coupon code must not be blank. Resume at step 1.
- 3b. The discount rate is 0 or less, or more than 1:
    - The system tells the admin the discount rate must be greater than 0.00 and at most 1.00. Resume at step 1.
- 3c. The usage limit is 0 or less:
    - The system tells the admin the usage limit must be positive. Resume at step 1.
- 3d. The valid-from time, the valid-to time or the usage limit is sent as an empty text or text that is not a valid value, such as "abc" (leaving it out is fine):
    - The system tells the admin which of them is not valid. Resume at step 1.
- 3e. The valid-to time is before the valid-from time:
    - The system tells the admin the valid-to time must not be before the valid-from time. Resume at step 1.
- 4a. A coupon with this code already exists:
    - The system tells the admin the coupon code already exists. Resume at step 1.

## Dependencies

What this use case's acceptance tests run to set a scenario up (Given) and to check its outcome (Then) ([how these are derived](../README.md#dependencies)).

- **Use cases (Given):** [UC-014 Create Admin](../UC-014-create-admin/use-case-narrative.md) (the scenario's admin publishes the coupon), [UC-004 Publish Coupon](../UC-004-publish-coupon/use-case-narrative.md) (a coupon that already exists)
- **Use cases (Then):** [UC-005 Browse Coupons](../UC-005-browse-coupons/use-case-narrative.md) (the published coupon)
- **External systems (stubbed):** none

## Acceptance criteria

See [acceptance-criteria.md](acceptance-criteria.md).
