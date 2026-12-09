package com.mycompany.myshop.backend.usecases;

// The authenticated caller, as the use cases see it: the token subject (what an order's owner is
// matched against), the display username, and whether they hold the ADMIN role. How a token becomes
// one of these is the presentation layer's business; the use cases only ask whose request it is.
public record CurrentUser(String subject, String username, boolean admin) { }
