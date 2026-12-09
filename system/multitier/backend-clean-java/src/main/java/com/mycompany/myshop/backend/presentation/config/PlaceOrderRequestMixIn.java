package com.mycompany.myshop.backend.presentation.config;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.mycompany.myshop.backend.usecases.CurrentUser;

/**
 * Keeps the caller out of the request body: it comes from the bearer token, so a client must not be
 * able to send one of its own. Kept as a mix-in so the use case's request stays free of Jackson.
 */
abstract class PlaceOrderRequestMixIn {

    @JsonIgnore
    private CurrentUser caller;
}
