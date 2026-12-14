---
id: UC-001
title: Place Order
status: implemented
---

# UC-001 Place Order — Acceptance criteria

Narrative: [use-case-narrative.md](use-case-narrative.md). Business rules: [business-rules.md](business-rules.md).

```gherkin
Feature: Place Order

@UC-001.1
Scenario: Order status should be placed after placing order
  When the customer places an order
  Then the order is placed successfully
  And the order status is PLACED

@UC-001.1
Scenario: Order number should start with ORD-
  When the customer places an order
  Then the order is placed successfully
  And the order number starts with "ORD-"

@UC-001.2
Scenario: Should calculate base price as product of unit price and quantity
  Given a product with unit price 20.00
  When the customer places an order with quantity 5
  Then the order is placed successfully
  And the base price is 100.00

@UC-001.3
Scenario: Should subtract the coupon discount from the base price
  Given a product with unit price 20.00
  And a coupon "SUMMER2025" with discount rate 0.15
  When the customer places an order with quantity 5 and coupon "SUMMER2025"
  Then the order is placed successfully
  And the base price is 100.00
  And the discount amount is 15.00
  And the subtotal is 85.00

@UC-001.3
Scenario: Should apply no discount when there is no coupon
  Given a product with unit price 20.00
  When the customer places an order with quantity 5 and no coupon
  Then the order is placed successfully
  And the discount amount is 0.00
  And the subtotal is 100.00

@UC-001.4
Scenario Outline: Should apply the tax rate of the shipping address's country
  Given country <country> has tax rate <tax rate>
  And a product with unit price <subtotal>
  When the customer places an order with quantity 1 shipped to an address in <country>
  Then the order is placed successfully
  And the tax rate is <tax rate>
  And the tax amount is <tax>
  And the total price is <total>

  Examples:
    | country | tax rate | subtotal | tax   | total  |
    | US      | 0.00     | 100.00   | 0.00  | 100.00 |
    | DE      | 0.19     | 50.00    | 9.50  | 59.50  |
    | GB      | 0.20     | 100.00   | 20.00 | 120.00 |

@UC-001.5
Scenario: Should increment coupon usage count after it is used
  Given a coupon "SUMMER2025" that has not been used
  When the customer places an order with coupon "SUMMER2025"
  Then the order is placed successfully
  And coupon "SUMMER2025" has been used 1 time

@UC-001.6
Scenario: Should record placement timestamp
  Given the Clock time is 2026-01-15T10:30:00Z
  When the customer places an order
  Then the order is placed successfully
  And the order was placed at 2026-01-15T10:30:00Z

@UC-001.7
Scenario: Should apply full price without promotion
  Given a product with unit price 20.00
  And no promotion is active
  And the country has tax rate 0.00
  When the customer places an order with quantity 5
  Then the order is placed successfully
  And the total price is 100.00

@UC-001.7
Scenario: Should apply discount when promotion is active
  Given a product with unit price 20.00
  And a promotion with discount 0.5 is active
  And the country has tax rate 0.00
  When the customer places an order with quantity 5
  Then the order is placed successfully
  And the total price is 50.00

@UC-001.8 @narrative-4a
Scenario: Should reject order with zero quantity
  When the customer places an order with quantity 0
  Then the order is rejected
  And the customer is told "Quantity must be positive"

@UC-001.8 @narrative-4a
Scenario Outline: Should reject order with invalid quantity
  When the customer places an order with quantity "<quantity>"
  Then the order is rejected
  And the customer is told "<message>"

  Examples:
    | quantity | message                      |
    | -10      | Quantity must be positive    |
    | 3.5      | Quantity must be an integer  |
    | lala     | Quantity must be an integer  |
    |          | Quantity must not be empty   |

@UC-001.9 @narrative-5b
Scenario: Should reject order with non-existent SKU
  When the customer places an order with SKU "NON-EXISTENT-SKU-12345"
  Then the order is rejected
  And the customer is told "Product does not exist for SKU: NON-EXISTENT-SKU-12345"

@UC-001.9 @narrative-5b
Scenario: Should reject order with missing SKU
  When the customer places an order with no SKU
  Then the order is rejected
  And the customer is told "SKU must not be empty"

@UC-001.10 @narrative-4b
Scenario Outline: Should reject order with an incomplete shipping address
  When the customer places an order shipped to an address with an empty <field>
  Then the order is rejected
  And the customer is told "<message>"

  Examples:
    | field       | message                 |
    | first name  | First name is required  |
    | last name   | Last name is required   |
    | street      | Street is required      |
    | postal code | Postal code is required |
    | city        | City is required        |
    | country     | Country is required     |

@UC-001.10 @narrative-4b
Scenario: Should treat a shipping address field of only spaces as empty
  When the customer places an order shipped to an address with city "   "
  Then the order is rejected
  And the customer is told "City is required"

@UC-001.10 @narrative-4b
Scenario: Should reject order shipped to a country that is not supported
  When the customer places an order shipped to an address in country "XX"
  Then the order is rejected
  And the customer is told "Country does not exist: XX"

@UC-001.11 @narrative-6a
Scenario: Should reject order with non-existent coupon
  When the customer places an order with coupon "INVALIDCOUPON"
  Then the order is rejected
  And the customer is told "Coupon code INVALIDCOUPON does not exist"
  And no order is stored

@UC-001.11 @narrative-6a
Scenario: Should reject order with expired coupon
  Given the Clock time is 2023-09-01T12:00:00Z
  And a coupon "SUMMER2023" valid from 2023-06-01T00:00:00Z to 2023-08-31T23:59:59Z
  When the customer places an order with coupon "SUMMER2023"
  Then the order is rejected
  And the customer is told "Coupon code SUMMER2023 has expired"

@UC-001.11 @narrative-6a
Scenario: Should reject order with coupon that has reached its usage limit
  Given a coupon "LIMITED2024" with usage limit 2
  And 2 orders have already used coupon "LIMITED2024"
  When the customer places an order with coupon "LIMITED2024"
  Then the order is rejected
  And the customer is told "Coupon code LIMITED2024 has exceeded its usage limit"

@UC-001.11
Scenario: Should place order with coupon that is one use under its usage limit
  Given a coupon "LIMITED2025" with usage limit 2
  And 1 order has already used coupon "LIMITED2025"
  When the customer places an order with coupon "LIMITED2025"
  Then the order is placed successfully
  And the order has applied coupon "LIMITED2025"

@UC-001.11 @narrative-6a
Scenario: Should reject order with coupon one second before its validity period
  Given the Clock time is 2023-05-31T23:59:59Z
  And a coupon "EARLY2023" valid from 2023-06-01T00:00:00Z to 2023-08-31T23:59:59Z
  When the customer places an order with coupon "EARLY2023"
  Then the order is rejected
  And the customer is told "Coupon code EARLY2023 is not yet valid"

@UC-001.11
Scenario: Should place order with coupon on the first second of its validity period
  Given the Clock time is 2023-06-01T00:00:00Z
  And a coupon "VALIDFROM2023" valid from 2023-06-01T00:00:00Z to 2023-08-31T23:59:59Z
  When the customer places an order with coupon "VALIDFROM2023"
  Then the order is placed successfully
  And the order has applied coupon "VALIDFROM2023"

@UC-001.11
Scenario: Should place order with coupon on the last second of its validity period
  Given the Clock time is 2023-08-31T23:59:59Z
  And a coupon "VALIDTO2023" valid from 2023-06-01T00:00:00Z to 2023-08-31T23:59:59Z
  When the customer places an order with coupon "VALIDTO2023"
  Then the order is placed successfully
  And the order has applied coupon "VALIDTO2023"

@UC-001.11 @narrative-6a
Scenario: Should reject order with coupon one second after its validity period
  Given the Clock time is 2023-09-01T00:00:00Z
  And a coupon "LATE2023" valid from 2023-06-01T00:00:00Z to 2023-08-31T23:59:59Z
  When the customer places an order with coupon "LATE2023"
  Then the order is rejected
  And the customer is told "Coupon code LATE2023 has expired"

@UC-001.12 @narrative-2a
Scenario: Admin should not be able to place order
  Given the user is logged in as an admin
  When the user places an order
  Then the order is rejected
  And the user is told "You do not have permission to perform this action"

@UC-001.13
Scenario: Should place order one second before year-end closing
  Given the Clock time is 2026-12-31T23:58:59Z
  When the customer places an order
  Then the order is placed successfully

@UC-001.13 @narrative-3a
Scenario: Should reject order placed at the start of year-end closing
  Given the Clock time is 2026-12-31T23:59:00Z
  When the customer places an order
  Then the order is rejected
  And the customer is told "Orders cannot be placed between 23:59 and 00:00 on December 31st"

@UC-001.13 @narrative-3a
Scenario: Should reject order placed at year end
  Given the Clock time is 2026-12-31T23:59:30Z
  When the customer places an order
  Then the order is rejected
  And the customer is told "Orders cannot be placed between 23:59 and 00:00 on December 31st"

@UC-001.13 @narrative-3a
Scenario: Should reject order placed at the last second of year-end closing
  Given the Clock time is 2026-12-31T23:59:59Z
  When the customer places an order
  Then the order is rejected
  And the customer is told "Orders cannot be placed between 23:59 and 00:00 on December 31st"

@UC-001.13
Scenario: Should place order when year-end closing is over
  Given the Clock time is 2027-01-01T00:00:00Z
  When the customer places an order
  Then the order is placed successfully

@UC-001.14 @narrative-5a
Scenario: Should reject order when ERP is unavailable
  Given the ERP is unavailable
  When the customer places an order
  Then the order is rejected
  And the customer is told product information can't be retrieved right now

@UC-001.14 @narrative-5a @api
Scenario: Should fail fast with service unavailable when ERP is down
  Given the ERP is unavailable
  When the customer places an order
  Then the order is rejected
  And the customer is told product information can't be retrieved right now
  And the response is 503 Service Unavailable with a Retry-After and a problem+json body

@UC-001.14 @narrative-5a @api
Scenario: Should fail fast with service unavailable when ERP is slow
  Given the ERP answers only after the system's outbound timeout
  When the customer places an order
  Then the order is rejected
  And the customer is told product information can't be retrieved right now
  And the response is 503 Service Unavailable with a Retry-After and a problem+json body

@UC-001.15
Scenario: Should store the shipping address with the order
  When the customer places an order shipped to "Ana Novak, Main St 1, 10115 Berlin, DE"
  Then the order is placed successfully
  And the order has shipping address "Ana Novak, Main St 1, 10115 Berlin, DE"
  And the order country is DE

@UC-001.16 @narrative-1a
Scenario: Should apply the tax rate of the country entered on Quick order
  Given country DE has tax rate 0.19
  And a product with unit price 20.00
  When the customer places a Quick order with quantity 1 for country DE
  Then the order is placed successfully
  And the tax rate is 0.19
  And the total price is 23.80

@UC-001.16 @narrative-1a
Scenario: Should reject a Quick order with a country that is not supported
  When the customer places a Quick order for country "XX"
  Then the order is rejected
  And the customer is told "Country does not exist: XX"

@UC-001.16 @narrative-1a
Scenario: Should reject a Quick order with no country
  When the customer places a Quick order with no country
  Then the order is rejected
  And the customer is told "Country must not be empty"

@UC-001.17
Scenario: Should round each amount once, half up
  Given a product with unit price 10.25
  And a coupon "ROUND15" with discount rate 0.15
  And country GB has tax rate 0.20
  When the customer places an order with quantity 1 for country GB and coupon "ROUND15"
  Then the order is placed successfully
  And the base price is 10.25
  And the discount amount is 1.54
  And the subtotal is 8.71
  And the tax amount is 1.74
  And the total price is 10.46

@UC-001.18 @narrative-2b @api
Scenario: Should require sign-in to place an order
  Given the user is not logged in
  When the user places an order
  Then the order is rejected
  And the user is told "Authentication is required"

@UC-001.19 @narrative-5c
Scenario: Should reject order above the available stock
  Given the ERP reports 2 units in stock for "DELL-XPS"
  When the customer places an order for 3 units of "DELL-XPS"
  Then the order is rejected
  And the customer is told "Only 2 units are in stock"

@UC-001.19
Scenario: Should place order for exactly the available stock
  Given the ERP reports 2 units in stock for "DELL-XPS"
  When the customer places an order for 2 units of "DELL-XPS"
  Then the order is placed successfully

@UC-001.20
Scenario: Should email the customer when the order is placed
  When the customer places an order
  Then the order is placed successfully
  And the customer is sent an "order placed" email with the order number

@UC-001.21 @narrative-10a
Scenario: Should place the order when the email service is down
  Given the email service is unavailable
  When the customer places an order
  Then the order is placed successfully
  And the email is sent once the email service is back

@UC-001.22
Scenario: The Notification system consumes OrderPlaced
  Given an order has been placed
  Then the Notification system receives the "OrderPlaced" event and records the "order placed" email for that order
```
