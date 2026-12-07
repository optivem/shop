package com.mycompany.myshop.testkit.driver.port.external.payment.dtos.error;

public class PaymentErrorResponse {
    private final String message;

    public PaymentErrorResponse(String message) {
        this.message = message;
    }

    public String getMessage() {
        return message;
    }

    @Override
    public String toString() {
        return message != null ? message : "";
    }
}
