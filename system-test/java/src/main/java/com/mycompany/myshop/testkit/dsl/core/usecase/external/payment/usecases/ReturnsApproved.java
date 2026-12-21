package com.mycompany.myshop.testkit.dsl.core.usecase.external.payment.usecases;

import com.mycompany.myshop.testkit.driver.port.dtos.error.SystemError;
import com.mycompany.myshop.testkit.driver.port.external.payment.PaymentDriver;
import com.mycompany.myshop.testkit.dsl.core.shared.UseCaseContext;
import com.mycompany.myshop.testkit.dsl.core.shared.UseCaseResult;
import com.mycompany.myshop.testkit.dsl.core.shared.VoidVerification;
import com.mycompany.myshop.testkit.dsl.core.usecase.external.payment.usecases.base.BasePaymentUseCase;

/** The Payment provider approves every payment, with this payment reference. */
public class ReturnsApproved extends BasePaymentUseCase<Void, VoidVerification> {
    private String paymentReference;

    public ReturnsApproved(PaymentDriver driver, UseCaseContext context) {
        super(driver, context);
    }

    public ReturnsApproved paymentReference(String paymentReference) {
        this.paymentReference = paymentReference;
        return this;
    }

    @Override
    public UseCaseResult<Void, VoidVerification> execute() {
        var result = driver.returnsApproved(paymentReference);

        return new UseCaseResult<>(result.mapError(e -> SystemError.of(e.getMessage())), context, VoidVerification::new);
    }
}
