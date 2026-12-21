package com.mycompany.myshop.backend.core.exceptions;

/**
 * The payment provider could not answer: it is unreachable, timed out, or returned an error status.
 * A declined payment is not this; that is an answer.
 */
public class PaymentUnavailableException extends RuntimeException {
    public PaymentUnavailableException(String message) {
        super(message);
    }

    public PaymentUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
