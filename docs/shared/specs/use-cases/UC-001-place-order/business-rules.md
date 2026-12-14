# Business Rules: Place Order

Use case: [UC-001 Place Order](use-case-narrative.md). Acceptance criteria: [acceptance-criteria.md](acceptance-criteria.md).

- BR-1. Base price = unit price x quantity.
- BR-2. When the ERP reports an active promotion, the promoted price = base price x the promotion's discount factor (a factor of 0.5 halves the price). With no active promotion, the promoted price is the base price.
- BR-3. Discount = promoted price x the coupon's discount rate. With no coupon, the discount is 0.
- BR-4. Subtotal = promoted price - discount.
- BR-5. Tax = subtotal x the tax rate of the shipping address's country. There is no separate country field; on Quick order (extension 1a) the entered country is used instead.
- BR-6. Total price = subtotal + tax.
- BR-7. Every amount is calculated exactly and rounded once, half up, when the order is stored: money to 2 decimals, rates to 4. Rounded amounts are not reused, so the total is the exact subtotal plus the exact tax, rounded (it can differ by 0.01 from the rounded subtotal plus the rounded tax).
- BR-8. A coupon can be used when it exists, the Clock's current time is inside its validity period (from its valid-from time to its valid-to time, both included; a coupon without one of them is not limited on that side), and it has been used fewer times than its usage limit (a coupon without a usage limit can be used any number of times).
- BR-9. Year-end closing: no orders are placed on December 31st from 23:59:00 to 23:59:59 (UTC, by the Clock). Orders are accepted again from 00:00:00 on January 1st.
- BR-10. A shipping address needs a first name, last name, street, postal code, city and country; a field that holds only spaces counts as empty. The country must be a supported shipping country: one the tax service has a rate for (today US, DE and GB, the same list as UC-010 Manage Profile).
- BR-11. The order keeps the shipping address it was placed with, and the order details show it.
- BR-12. Stock: an order is placed only when its quantity is no more than the product's available quantity, as the ERP reports it; an order for exactly the available quantity is placed. An order above it is rejected with the number of units in stock. A product with 0 available is out of stock, so no quantity can be ordered.
- BR-13. Payment: the customer pays the order's total (BR-6) through the Payment provider before the order is stored. If the provider approves, the order is placed and keeps the provider's payment reference, which the order details show. If it declines, or can't be reached, no order is placed and no coupon use is recorded; the customer is told the payment was declined, or that payment is temporarily unavailable. A payment is never taken for an order that is not placed.
- BR-14. Email: once the order is placed, the system sends the customer an "order placed" email with the order number through the Email service. The send never blocks or undoes the order: if the Email service is unavailable, the order stays placed and the email is sent once the service is back. The Notification system receives the "OrderPlaced" event and records the "order placed" email for that order.
