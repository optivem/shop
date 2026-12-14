# Business Rules: Ship Order

Use case: [UC-012 Ship Order](use-case-narrative.md). Acceptance criteria: [acceptance-criteria.md](acceptance-criteria.md).

- BR-1. Shipping an order sets its status to SHIPPED and keeps the Carrier's tracking number with the order. Nothing else about the order changes.
- BR-2. Only a PLACED order can be shipped. A cancelled, shipped or delivered order cannot be. The order details offer Ship Order only while the order is PLACED.
- BR-3. Only an admin can ship an order, and an admin can ship any customer's order. Only an admin is offered Ship Order; a customer's order details never offer it, not even on their own PLACED order.
- BR-4. The shipment is created with the Carrier, for the order's shipping address, before the order's status changes. The Carrier answers with the tracking number. If the Carrier can't be reached, the order stays PLACED and has no tracking number.
- BR-5. A shipped order can no longer be cancelled (UC-003 Cancel Order): once the order is SHIPPED, neither Ship Order nor Cancel Order is offered.
- BR-6. Email: once the order is delivered, the system sends the customer an "order delivered" email through the Email service. The send never blocks or undoes the delivery: if the Email service is unavailable, the order stays delivered and the email is sent once the service is back.
