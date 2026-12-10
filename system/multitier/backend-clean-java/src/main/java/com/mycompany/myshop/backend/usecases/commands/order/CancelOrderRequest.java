package com.mycompany.myshop.backend.usecases.commands.order;

import com.mycompany.myshop.backend.usecases.CurrentUser;

// The caller decides which orders can be cancelled: a customer's own, or any order for an admin.
public record CancelOrderRequest(String orderNumber, CurrentUser caller) { }
