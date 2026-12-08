package com.mycompany.myshop.backend.usecases.queries.common;

import java.time.Instant;

// The Clock's time, for a query that reports something worked out against it (a coupon's status).
// A port of the read side's own: a pure query does not reach into the domain, where ClockGateway lives.
public interface QueryClock {

    Instant now();
}
