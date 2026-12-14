package com.mycompany.myshop.systemtest.latest.contract.email;

import com.mycompany.myshop.systemtest.configuration.BaseConfigurableTest;
import com.mycompany.myshop.testkit.driver.port.external.email.EmailDriver;
import com.mycompany.myshop.testkit.driver.port.external.email.dtos.SendEmailRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * What the Email service promises: it accepts a message and records it so it can be looked up, or it is unavailable.
 * The simulator picks the outcome from the recipient; the stub is told which outcome to give.
 */
public abstract class BaseEmailContractTest extends BaseConfigurableTest {
    private static final String RECORDED_ID = "EML-000123";
    private static final String UNAVAILABLE_RECIPIENT = "unavailable@example.com";

    protected EmailDriver driver;

    @BeforeEach
    void setUpDriver() {
        driver = createEmailDriver(loadConfiguration());
    }

    @AfterEach
    void tearDownDriver() throws Exception {
        driver.close();
    }

    @Test
    void shouldBeAbleToGoToEmail() {
        assertThat(driver.goToEmail().isSuccess()).isTrue();
    }

    @Test
    void shouldAcceptAndRecordAnEmail() {
        var request = email("customer@example.com");
        driver.returnsAccepted(RECORDED_ID, request).getValue();

        var sent = driver.send(request);

        assertThat(sent.isSuccess()).as("send failed: %s", sent.isFailure() ? sent.getError() : "").isTrue();
        assertThat(sent.getValue().getStatus()).isEqualTo("SENT");
        assertThat(sent.getValue().getId()).isNotBlank();

        var found = driver.findSent(sent.getValue().getId());

        assertThat(found.isSuccess()).as("findSent failed: %s", found.isFailure() ? found.getError() : "").isTrue();
        assertThat(found.getValue().getTo()).isEqualTo("customer@example.com");
        assertThat(found.getValue().getType()).isEqualTo("ORDER_PLACED");
        assertThat(found.getValue().getOrderNumber()).isEqualTo("ORD-1001");
    }

    @Test
    void shouldFailWhenEmailServiceIsUnavailable() {
        driver.returnsUnavailable().getValue();

        var result = driver.send(email(UNAVAILABLE_RECIPIENT));

        assertThat(result.isFailure()).isTrue();
    }

    private static SendEmailRequest email(String to) {
        return SendEmailRequest.builder().to(to).type("ORDER_PLACED").orderNumber("ORD-1001").build();
    }
}
