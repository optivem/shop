package com.mycompany.myshop.backend.domain.gateways;

// The operation says what the carrier was asked for, which decides what the client is told.
public class CarrierGatewayException extends GatewayException {

    public enum Operation {
        SHIPPING,
        TRACKING
    }

    private final Operation operation;

    public CarrierGatewayException(Operation operation, String message) {
        super(message);
        this.operation = operation;
    }

    public CarrierGatewayException(Operation operation, String message, Throwable cause) {
        super(message, cause);
        this.operation = operation;
    }

    public Operation getOperation() {
        return operation;
    }
}
