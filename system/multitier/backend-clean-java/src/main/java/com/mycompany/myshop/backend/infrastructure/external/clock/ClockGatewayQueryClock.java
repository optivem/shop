package com.mycompany.myshop.backend.infrastructure.external.clock;

import com.mycompany.myshop.backend.domain.gateways.ClockGateway;
import com.mycompany.myshop.backend.usecases.queries.common.QueryClock;

import java.time.Instant;

/** Gives the read side the same Clock the write side uses. */
public class ClockGatewayQueryClock implements QueryClock {

    private final ClockGateway clockGateway;

    public ClockGatewayQueryClock(ClockGateway clockGateway) {
        this.clockGateway = clockGateway;
    }

    @Override
    public Instant now() {
        return clockGateway.getCurrentTime();
    }
}
