package com.mycompany.myshop.backend.core.exceptions;

/**
 * The carrier could not answer: it is unreachable, timed out, or returned an error status or an answer
 * that cannot be used. The operation says what it was asked for, which decides what the client is told.
 */
public class CarrierUnavailableException extends RuntimeException {

    public enum Operation {
        SHIPPING,
        TRACKING
    }

    private final Operation operation;

    public CarrierUnavailableException(Operation operation, String message) {
        super(message);
        this.operation = operation;
    }

    public CarrierUnavailableException(Operation operation, String message, Throwable cause) {
        super(message, cause);
        this.operation = operation;
    }

    public Operation getOperation() {
        return operation;
    }
}
