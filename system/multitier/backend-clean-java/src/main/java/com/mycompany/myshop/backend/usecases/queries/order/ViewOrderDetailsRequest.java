package com.mycompany.myshop.backend.usecases.queries.order;

import com.mycompany.myshop.backend.usecases.CurrentUser;

// The caller decides which orders can be opened: a customer's own, or any order for an admin.
public record ViewOrderDetailsRequest(String orderNumber, CurrentUser caller) { }
