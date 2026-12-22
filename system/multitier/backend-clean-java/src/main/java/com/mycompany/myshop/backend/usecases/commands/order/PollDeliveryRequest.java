package com.mycompany.myshop.backend.usecases.commands.order;

import com.mycompany.myshop.backend.usecases.CurrentUser;

public record PollDeliveryRequest(String orderNumber, CurrentUser caller) { }
