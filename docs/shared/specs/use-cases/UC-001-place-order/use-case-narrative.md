---
id: UC-001
title: Place Order
---

# UC-001 Place Order

**Primary actor:** Customer
**Secondary actors:** ERP, Clock, Tax, Payment, Email

## Main Success Scenario
1. The customer submits an order for a product: its SKU, a quantity, a shipping address (first name, last name, street, postal code, city and country) and, optionally, a coupon code.
2. The system checks that the user is allowed to place orders.
3. The system checks with the Clock that orders are being accepted at this time ([BR-9](business-rules.md)).
4. The system validates the quantity and the shipping address ([BR-10](business-rules.md)).
5. The system gets the product, its unit price and its available quantity from the ERP, and whether a promotion is active. It checks the ordered quantity against the available quantity ([BR-12](business-rules.md)).
6. The system validates the coupon ([BR-8](business-rules.md)).
7. The system calculates the price: the base price, the promotion if the ERP reports one, the coupon discount, the subtotal, tax at the rate of the shipping address's country and the total, rounding each amount once ([BR-1 to BR-7](business-rules.md)).
8. The system takes the payment for the total from the Payment provider ([BR-13](business-rules.md)), stores the order with its shipping address and the payment reference, and records the coupon use ([BR-11](business-rules.md)).
9. The system shows the customer the order confirmation with the order number.
10. The system sends the customer an "order placed" email with the order number, and the Notification system records it ([BR-14](business-rules.md)). The email is sent after the order is stored, never before.

## Extensions
- 1a. The customer orders through Quick order, which takes a country instead of a full shipping address:
    - Quick order's country is prefilled from the country of the customer's saved profile address (UC-010 Manage Profile). The order is placed without a street address and is taxed at the rate of the entered country. If the country is missing or not supported, the system tells the customer to enter a valid country and the customer corrects it. Resume at step 2.
- 2a. The user is an admin:
    - The system tells the user they don't have permission. The use case ends.
- 2b. The user is not logged in:
    - The system tells the user authentication is required. The use case ends.
- 3a. It is between 23:59 and 00:00 on December 31st ([BR-9](business-rules.md)):
    - The system tells the customer orders can't be placed during year-end closing. The use case ends.
- 4a. The quantity is missing, not a whole number, or not positive:
    - The system tells the customer the quantity must be a positive whole number. Resume at step 1.
- 4b. The shipping address is incomplete, or its country is not a supported shipping country:
    - The system tells the customer which address fields to correct. Resume at step 1.
- 5a. The ERP is unavailable:
    - The system tells the customer product information can't be retrieved right now. The use case ends.
- 5b. The SKU is missing, or no product has that SKU:
    - The system tells the customer the product doesn't exist. Resume at step 1.
- 5c. The quantity is above the product's available quantity ([BR-12](business-rules.md)):
    - The system tells the customer the order is rejected because only that many units are in stock. Resume at step 1.
- 6a. The coupon doesn't exist, is not yet valid, has expired or has reached its usage limit ([BR-8](business-rules.md)):
    - The system tells the customer the coupon can't be used. Resume at step 1.

- 8a. The Payment provider declines the payment ([BR-13](business-rules.md)):
    - The system places no order and records no coupon use, and tells the customer the payment was declined. The use case ends.
- 8b. The Payment provider is unavailable ([BR-13](business-rules.md)):
    - The system places no order and records no coupon use, and tells the customer payment is temporarily unavailable. The use case ends.
- 10a. The Email service is unavailable ([BR-14](business-rules.md)):
    - The order stays placed and the customer sees the confirmation. The system sends the email once the Email service is back.

## Dependencies

What this use case's acceptance tests run to set a scenario up (Given) and to check its outcome (Then) ([how these are derived](../README.md#dependencies)).

- **Use cases (Given):** [UC-014 Create Admin](../UC-014-create-admin/use-case-narrative.md) (the scenario's admin publishes the coupons), [UC-004 Publish Coupon](../UC-004-publish-coupon/use-case-narrative.md), [UC-001 Place Order](../UC-001-place-order/use-case-narrative.md) (orders placed earlier)
- **Use cases (Then):** [UC-002 View Order](../UC-002-view-order/use-case-narrative.md) (the placed order), [UC-005 Browse Coupons](../UC-005-browse-coupons/use-case-narrative.md) (the coupon's usage count)
- **External systems (stubbed):** ERP, Tax, Clock, Payment, Email

## Acceptance criteria

See [acceptance-criteria.md](acceptance-criteria.md).
