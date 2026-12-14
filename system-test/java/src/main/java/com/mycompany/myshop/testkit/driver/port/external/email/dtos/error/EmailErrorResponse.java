package com.mycompany.myshop.testkit.driver.port.external.email.dtos.error;

public class EmailErrorResponse {
    private final String message;

    public EmailErrorResponse(String message) {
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
