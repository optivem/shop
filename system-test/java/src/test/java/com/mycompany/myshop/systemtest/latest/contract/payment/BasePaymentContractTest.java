package com.mycompany.myshop.systemtest.latest.contract.payment;

import com.mycompany.myshop.systemtest.configuration.BaseConfigurableTest;
import com.mycompany.myshop.testkit.driver.port.external.payment.PaymentDriver;
import com.mycompany.myshop.testkit.driver.port.external.payment.dtos.PayRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * What the Payment provider promises: it approves a payment with a reference, declines one, or is unavailable.
 * The simulator picks the outcome from the payment token; the stub is told which outcome to give.
 */
public abstract class BasePaymentContractTest extends BaseConfigurableTest {
    private static final String APPROVED_REFERENCE = "PAY-000123";

    protected PaymentDriver driver;

    @BeforeEach
    void setUpDriver() {
        driver = createPaymentDriver(loadConfiguration());
    }

    @AfterEach
    void tearDownDriver() throws Exception {
        driver.close();
    }

    /** Makes the provider approve the next payment (the stub is told, the simulator needs nothing). */
    protected void givenApproves() {
        driver.returnsApproved(APPROVED_REFERENCE).getValue();
    }

    protected void givenDeclines() {
        driver.returnsDeclined().getValue();
    }

    protected void givenUnavailable() {
        driver.returnsUnavailable().getValue();
    }

    @Test
    void shouldBeAbleToGoToPayment() {
        assertThat(driver.goToPayment().isSuccess()).isTrue();
    }

    @Test
    void shouldApprovePaymentWithReference() {
        givenApproves();

        var result = driver.pay(pay("tok_approved"));

        assertThat(result.isSuccess()).as("pay failed: %s", result.isFailure() ? result.getError() : "").isTrue();
        assertThat(result.getValue().getStatus()).isEqualTo("APPROVED");
        assertThat(result.getValue().getPaymentReference()).isNotBlank();
    }

    @Test
    void shouldDeclinePaymentWithoutReference() {
        givenDeclines();

        var result = driver.pay(pay("tok_declined"));

        assertThat(result.isSuccess()).as("pay failed: %s", result.isFailure() ? result.getError() : "").isTrue();
        assertThat(result.getValue().getStatus()).isEqualTo("DECLINED");
        assertThat(result.getValue().getPaymentReference()).isNull();
    }

    @Test
    void shouldFailWhenPaymentProviderIsUnavailable() {
        givenUnavailable();

        var result = driver.pay(pay("tok_unavailable"));

        assertThat(result.isFailure()).isTrue();
    }

    private static PayRequest pay(String paymentToken) {
        return PayRequest.builder().amount(new BigDecimal("25.00")).paymentToken(paymentToken).build();
    }
}
