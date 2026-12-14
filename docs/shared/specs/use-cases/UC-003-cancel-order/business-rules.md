# Business Rules: Cancel Order

Use case: [UC-003 Cancel Order](use-case-narrative.md). Acceptance criteria: [acceptance-criteria.md](acceptance-criteria.md).

- BR-1. Cancelling an order sets its status to CANCELLED. Nothing else about the order changes.
- BR-2. An order that is already cancelled cannot be cancelled again. The order details offer Cancel Order only while the order is PLACED; a cancelled, shipped or delivered order shows no Cancel Order option.
- BR-3. Year-end blackout: no order can be cancelled on December 31st from 22:00:00 to 22:30:00 UTC, both ends included. The current time comes from the Clock. Outside that window (any other time on December 31st, or any other day) cancelling is allowed.
- BR-4. A customer can cancel only their own orders. Another customer's order is answered as if it did not exist. An admin can cancel any customer's order.
- BR-5. Email: once the order is cancelled, the system sends the customer an "order cancelled" email through the Email service. The send never blocks or undoes the cancellation: if the Email service is unavailable, the order stays cancelled and the email is sent once the service is back.
