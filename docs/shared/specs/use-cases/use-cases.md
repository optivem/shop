# MyShop — Use Case Diagram

Actors, use cases and the external systems they call. The [use case index](README.md) links each use case to its narrative, business rules and acceptance criteria (GitHub renders Mermaid without clickable links).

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
