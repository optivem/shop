package com.mycompany.myshop.testkit.driver.port.external.carrier.dtos.error;

public class CarrierErrorResponse {
    private final String message;

    public CarrierErrorResponse(String message) {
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
