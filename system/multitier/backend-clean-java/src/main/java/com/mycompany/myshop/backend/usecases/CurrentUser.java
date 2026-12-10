package com.mycompany.myshop.backend.usecases;

// The authenticated caller, as the use cases see it: the token subject (what an order's owner is
// matched against), the display username, and whether they hold the ADMIN role. How a token becomes
// one of these is the presentation layer's business; the use cases only ask whose request it is.
public record CurrentUser(String subject, String username, boolean admin) {

    // The owner filter this caller's reads are scoped to: null for an admin (every owner), the token
    // subject for a customer. Only meaningful when canSeeOwnedOrders() holds.
    public String ownerScope() {
        return admin ? null : subject;
    }

    // A customer with no subject owns nothing that can be matched, so they see no orders at all;
    // treating the missing subject as "no filter" would show them everyone's.
    public boolean canSeeOwnedOrders() {
        return admin || subject != null;
    }

    // Whether this caller may see or act on an order with this owner: an admin any order, a customer
    // only the orders whose owner is their subject.
    public boolean mayAccess(String owner) {
        return admin || subject != null && subject.equals(owner);
    }
}
