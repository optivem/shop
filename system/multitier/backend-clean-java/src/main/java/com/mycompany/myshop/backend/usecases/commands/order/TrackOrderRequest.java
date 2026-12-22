package com.mycompany.myshop.backend.usecases.commands.order;

import com.mycompany.myshop.backend.usecases.CurrentUser;

// The caller decides which orders can be tracked: a customer's own, or any order for an admin.
public record TrackOrderRequest(String orderNumber, CurrentUser caller) { }
