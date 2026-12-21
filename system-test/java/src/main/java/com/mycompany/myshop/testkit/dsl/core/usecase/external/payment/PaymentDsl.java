package com.mycompany.myshop.testkit.dsl.core.usecase.external.payment;

import com.mycompany.myshop.testkit.common.Closer;
import com.mycompany.myshop.testkit.driver.port.external.payment.PaymentDriver;
import com.mycompany.myshop.testkit.dsl.core.shared.UseCaseContext;
import com.mycompany.myshop.testkit.dsl.core.usecase.external.payment.usecases.ReturnsApproved;
import com.mycompany.myshop.testkit.dsl.core.usecase.external.payment.usecases.ReturnsDeclined;
import com.mycompany.myshop.testkit.dsl.core.usecase.external.payment.usecases.ReturnsUnavailable;

public class PaymentDsl implements AutoCloseable {
    protected final PaymentDriver driver;
    protected final UseCaseContext context;

    public PaymentDsl(PaymentDriver driver, UseCaseContext context) {
        this.driver = driver;
        this.context = context;
    }

    @Override
    public void close() {
        Closer.close(driver);
    }

    public ReturnsApproved returnsApproved() {
        return new ReturnsApproved(driver, context);
    }

    public ReturnsDeclined returnsDeclined() {
        return new ReturnsDeclined(driver, context);
    }

    public ReturnsUnavailable returnsUnavailable() {
        return new ReturnsUnavailable(driver, context);
    }
}
