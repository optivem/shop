package com.mycompany.myshop.testkit.dsl.core.scenario.given.steps;

import com.mycompany.myshop.testkit.dsl.core.scenario.given.GivenImpl;
import com.mycompany.myshop.testkit.dsl.core.usecase.UseCaseDsl;
import com.mycompany.myshop.testkit.dsl.port.given.steps.GivenPayment;

/**
 * The Payment provider's answer to every payment of the scenario: approved with a reference, declined, or
 * unavailable. It is staged after the other givens, so orders placed as givens are still paid.
 */
public class GivenPaymentImpl extends BaseGivenStep implements GivenPayment {
    private enum Outcome { APPROVED, DECLINED, UNAVAILABLE }

    private Outcome outcome;
    private String paymentReference;

    public GivenPaymentImpl(GivenImpl given) {
        super(given);
    }

    @Override
    public GivenPaymentImpl approves(String paymentReference) {
        this.outcome = Outcome.APPROVED;
        this.paymentReference = paymentReference;
        return this;
    }

    @Override
    public GivenPaymentImpl declines() {
        this.outcome = Outcome.DECLINED;
        return this;
    }

    @Override
    public GivenPaymentImpl unavailable() {
        this.outcome = Outcome.UNAVAILABLE;
        return this;
    }

    @Override
    public void execute(UseCaseDsl app) {
        if (outcome == null) {
            return;
        }
        switch (outcome) {
            case APPROVED -> app.payment().returnsApproved()
                    .paymentReference(paymentReference)
                    .execute()
                    .shouldSucceed();
            case DECLINED -> app.payment().returnsDeclined()
                    .execute()
                    .shouldSucceed();
            case UNAVAILABLE -> app.payment().returnsUnavailable()
                    .execute()
                    .shouldSucceed();
        }
    }
}
