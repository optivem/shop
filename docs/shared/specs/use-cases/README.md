# MyShop — Use Cases

This is the index of every MyShop use case. Each use case has its own folder here:

- `use-case-narrative.md`: the narrative (actors, main success scenario, extensions).
- `business-rules.md`: the numbered business rules, only when the use case has rules.
- `acceptance-criteria.md`: front matter (`id`, `title`, `status`) plus Gherkin scenarios tagged `@UC-NNN.M`. `status: implemented` means the acceptance tests exist and the spec gate enforces the use case; `status: planned` means it is specified but not built yet, and the gate skips it.

## Diagram

```mermaid
graph LR
    Visitor([Visitor])
    Customer([Customer])
    Admin([Admin])
    ERP([ERP])
    Clock([Clock])
    Tax([Tax])
    Payment([Payment])
    Carrier([Carrier])

    Visitor --> BrowseCatalog(UC-006 Browse Catalog)
    Visitor --> ViewProduct(UC-007 View Product)
    Visitor --> ManageCart(UC-008 Manage Cart)
    Visitor --> CreateCustomer(UC-013 Register Customer)

    Customer --> PlaceOrder(UC-001 Place Order)
    Customer --> ViewOrder(UC-002 View Order)
    Customer --> CancelOrder(UC-003 Cancel Order)
    Customer --> TrackOrder(UC-015 Track Order)
    Customer --> CheckOut(UC-009 Check Out)
    Customer --> ManageProfile(UC-010 Manage Profile)

    Admin --> PublishCoupon(UC-004 Publish Coupon)
    Admin --> BrowseCoupons(UC-005 Browse Coupons)
    Admin --> ViewAllOrders(UC-011 Browse Order History)
    Admin --> ShipOrder(UC-012 Ship Order)
    Admin --> CreateAdmin(UC-014 Create Admin)
    Admin --> BrowseCustomers(UC-016 Browse Customers)

    CheckOut -.->|includes| PlaceOrder

    PlaceOrder --> ERP
    BrowseCatalog --> ERP
    ViewProduct --> ERP
    ManageCart --> ERP
    PlaceOrder --> Clock
    CancelOrder --> Clock
    PlaceOrder --> Tax
    PlaceOrder --> Payment
    ShipOrder --> Carrier
    TrackOrder --> Carrier
```

GitHub renders Mermaid without clickable links, so use the table below to open each use case.

## Use cases

The use cases are grouped by area; the IDs keep their original numbering, so they aren't consecutive within a group.

### Orders

| ID | Name | Primary actor | Status (spec gate) |
|---|---|---|---|
| UC-001 | [Place Order](UC-001-place-order/use-case-narrative.md) | Customer | implemented |
| UC-002 | [View Order](UC-002-view-order/use-case-narrative.md) | Customer | implemented |
| UC-003 | [Cancel Order](UC-003-cancel-order/use-case-narrative.md) | Customer | implemented |
| UC-011 | [Browse Order History](UC-011-view-all-orders/use-case-narrative.md) | Admin | implemented |
| UC-012 | [Ship Order](UC-012-ship-order/use-case-narrative.md) | Admin | implemented |
| UC-015 | [Track Order](UC-015-track-order/use-case-narrative.md) | Customer | planned |

### Coupons

| ID | Name | Primary actor | Status (spec gate) |
|---|---|---|---|
| UC-004 | [Publish Coupon](UC-004-publish-coupon/use-case-narrative.md) | Admin | implemented |
| UC-005 | [Browse Coupons](UC-005-browse-coupons/use-case-narrative.md) | Admin | implemented |

### Catalog and cart

| ID | Name | Primary actor | Status (spec gate) |
|---|---|---|---|
| UC-006 | [Browse Catalog](UC-006-browse-catalog/use-case-narrative.md) | Visitor | implemented |
| UC-007 | [View Product](UC-007-view-product/use-case-narrative.md) | Visitor | implemented |
| UC-008 | [Manage Cart](UC-008-manage-cart/use-case-narrative.md) | Visitor | implemented |
| UC-009 | [Check Out](UC-009-check-out/use-case-narrative.md) | Customer | implemented |

### Accounts

| ID | Name | Primary actor | Status (spec gate) |
|---|---|---|---|
| UC-010 | [Manage Profile](UC-010-manage-profile/use-case-narrative.md) | Customer | implemented |
| UC-013 | [Register Customer](UC-013-create-customer/use-case-narrative.md) | Visitor | implemented |
| UC-014 | [Create Admin](UC-014-create-admin/use-case-narrative.md) | Admin | planned |
| UC-016 | [Browse Customers](UC-016-browse-customers/use-case-narrative.md) | Admin | planned |

Secondary actors: ERP supplies product data (Place Order, Browse Catalog, View Product, and current prices in Manage Cart). Clock supplies the current time where time matters (Place Order, including coupon validity; Cancel Order). Payment takes the order's payment (Place Order). Check Out reaches ERP, Clock and Payment through Place Order. Carrier creates the shipment and its tracking number (Ship Order) and reports where the shipment is, including its delivery (Track Order). The sign-in accounts of Register Customer and Create Admin live in the identity provider (Keycloak).

## Dependencies

Each use case's narrative ends with a **Dependencies** section: which use cases its acceptance tests run, and which external systems they stub. The [README](../../../../README.md#use-case-dependencies) shows them all as one tree. They come from the test kit's scenario DSL ([Given steps](../../../../system-test/java/src/main/java/com/mycompany/myshop/testkit/dsl/core/scenario/given/steps), [Then steps](../../../../system-test/java/src/main/java/com/mycompany/myshop/testkit/dsl/core/scenario/then/steps), [default givens](../../../../system-test/java/src/main/java/com/mycompany/myshop/testkit/dsl/core/scenario/DefaultGivens.java)) and from what each use case's scenarios use:

- **Use cases (Given):** the use cases a scenario runs to set itself up. A coupon is published through Publish Coupon. An order is placed through Place Order, then cancelled through Cancel Order or delivered through Deliver Order when the scenario needs that status. A saved profile goes through Manage Profile, and a new customer through Register Customer. A use case lists itself when its scenarios set up earlier state through it (an order already placed, a coupon that already exists).
- **Use cases (Then):** the use cases a scenario runs to check its outcome. An order is read back through View Order, a coupon (with its usage count) through Browse Coupons, and a profile through Manage Profile. A Then that only checks the use case's own result is not listed.
- **Admin:** every scenario that publishes a coupon, delivers an order, browses coupons or signs in as an admin uses its own admin, so it lists Create Admin. That includes every scenario with an order: the test kit publishes a default coupon whenever a scenario places orders.
- **Customers:** a scenario that needs a customer with no history runs Register Customer. Other scenarios sign in as one of the shared test customers seeded in the identity provider.
- **External systems (stubbed):** the ERP (products and promotions, or an ERP outage), Tax (a country's tax rate) and the Clock (the current time, including the time an order is placed at). The test kit also stages a default product, promotion and tax rate before most operations; they are listed only where a scenario relies on them, as every placed order does.
