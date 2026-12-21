package com.mycompany.myshop.backend.domain.values;

// The payment provider's answer to one payment: approved, with the provider's reference for it, or
// declined, with none. Both are answers; a provider that does not answer is a PaymentGatewayException.
public record Payment(boolean approved, String reference) {

    public static Payment approved(String reference) {
        return new Payment(true, reference);
    }

    public static Payment declined() {
        return new Payment(false, null);
    }
}
