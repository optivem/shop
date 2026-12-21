package com.mycompany.myshop.backend.domain.gateways;

public class PaymentGatewayException extends GatewayException {

    public PaymentGatewayException(String message) {
        super(message);
    }

    public PaymentGatewayException(String message, Throwable cause) {
        super(message, cause);
    }
}
