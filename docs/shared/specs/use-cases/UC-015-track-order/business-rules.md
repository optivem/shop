# Business Rules: Track Order

Use case: [UC-015 Track Order](use-case-narrative.md). Acceptance criteria: [acceptance-criteria.md](acceptance-criteria.md).

- BR-1. Only a SHIPPED order can be tracked. A customer can track only their own orders; another customer's order is answered as if it did not exist, so its existence is not revealed (as in UC-002 BR-6).
- BR-2. Tracking shows the order's tracking number and the shipment's status as the Carrier reports it now: in transit or delivered.
- BR-3. Delivery: when the Carrier reports the shipment as delivered, the order's status becomes DELIVERED. Apart from an admin marking a placed order delivered by hand (UC-012 Ship Order), this is the only way an order becomes DELIVERED. A DELIVERED order keeps its tracking number.
