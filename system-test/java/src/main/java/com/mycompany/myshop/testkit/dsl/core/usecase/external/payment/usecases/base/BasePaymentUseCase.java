package com.mycompany.myshop.testkit.dsl.core.usecase.external.payment.usecases.base;

import com.mycompany.myshop.testkit.driver.port.external.payment.PaymentDriver;
import com.mycompany.myshop.testkit.dsl.core.shared.BaseUseCase;
import com.mycompany.myshop.testkit.dsl.core.shared.UseCaseContext;

public abstract class BasePaymentUseCase<R, V> extends BaseUseCase<PaymentDriver, R, V> {
    protected BasePaymentUseCase(PaymentDriver driver, UseCaseContext context) {
        super(driver, context);
    }
}
