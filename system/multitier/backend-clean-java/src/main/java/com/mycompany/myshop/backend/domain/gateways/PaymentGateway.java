package com.mycompany.myshop.backend.domain.gateways;

import com.mycompany.myshop.backend.domain.values.Money;
import com.mycompany.myshop.backend.domain.values.Payment;

public interface PaymentGateway {

    // Takes the amount with the token the customer pays with, passed to the provider unchanged.
    Payment pay(Money amount, String paymentToken);
}
