package com.mycompany.myshop.systemtest.configuration;

import com.mycompany.myshop.testkit.driver.adapter.events.KafkaOrderPlacedEventsDriver;
import com.mycompany.myshop.testkit.dsl.core.usecase.UseCaseDsl;
import com.mycompany.myshop.testkit.driver.port.external.carrier.CarrierDriver;
import com.mycompany.myshop.testkit.driver.port.external.clock.ClockDriver;
import com.mycompany.myshop.testkit.driver.port.external.erp.ErpDriver;
import com.mycompany.myshop.testkit.driver.port.external.email.EmailDriver;
import com.mycompany.myshop.testkit.driver.port.external.payment.PaymentDriver;
import com.mycompany.myshop.testkit.driver.port.external.tax.TaxDriver;
import com.mycompany.myshop.testkit.channel.ChannelType;
import com.mycompany.myshop.testkit.dsl.port.ChannelMode;
import com.mycompany.myshop.testkit.dsl.port.ExternalSystemMode;
import com.mycompany.myshop.testkit.driver.port.MyShopDriver;
import com.mycompany.myshop.testkit.driver.adapter.external.carrier.CarrierRealDriver;
import com.mycompany.myshop.testkit.driver.adapter.external.carrier.CarrierStubDriver;
import com.mycompany.myshop.testkit.driver.adapter.external.clock.ClockRealDriver;
import com.mycompany.myshop.testkit.driver.adapter.external.clock.ClockStubDriver;
import com.mycompany.myshop.testkit.driver.adapter.external.erp.ErpRealDriver;
import com.mycompany.myshop.testkit.driver.adapter.external.erp.ErpStubDriver;
import com.mycompany.myshop.testkit.driver.adapter.external.email.EmailRealDriver;
import com.mycompany.myshop.testkit.driver.adapter.external.email.EmailStubDriver;
import com.mycompany.myshop.testkit.driver.adapter.external.payment.PaymentRealDriver;
import com.mycompany.myshop.testkit.driver.adapter.external.payment.PaymentStubDriver;
import com.mycompany.myshop.testkit.driver.adapter.external.tax.TaxRealDriver;
import com.mycompany.myshop.testkit.driver.adapter.external.tax.TaxStubDriver;
import com.mycompany.myshop.testkit.driver.adapter.api.MyShopApiDriver;
import com.mycompany.myshop.testkit.driver.adapter.external.identity.KeycloakIdentityProviderDriver;
import com.mycompany.myshop.testkit.driver.adapter.ui.MyShopUiDriver;
import com.mycompany.myshop.systemtest.infrastructure.playwright.BrowserLifecycleExtension;
import com.mycompany.myshop.testkit.driver.port.events.OrderPlacedEventsDriver;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.extension.ExtendWith;

@ExtendWith(BrowserLifecycleExtension.class)
public abstract class BaseConfigurableTest {
    /** KAFKA_BOOTSTRAP_SERVERS value of a stack that runs no Kafka broker. */
    private static final String NO_KAFKA = "none";

    protected Environment getFixedEnvironment() {
        return null;
    }

    protected ExternalSystemMode getFixedExternalSystemMode() {
        return null;
    }

    protected ChannelMode getFixedChannelMode() {
        return null;
    }

    protected Configuration loadConfiguration() {
        var environment = PropertyLoader.getEnvironment(getFixedEnvironment());
        var externalSystemMode = PropertyLoader.getExternalSystemMode(getFixedExternalSystemMode());
        var channelMode = PropertyLoader.getChannelMode(getFixedChannelMode());

        return ConfigurationLoader.load(environment, externalSystemMode, channelMode);
    }

    protected String requireKeycloakBaseUrl(Configuration configuration) {
        var keycloakBaseUrl = configuration.getKeycloakBaseUrl();
        if (keycloakBaseUrl == null || keycloakBaseUrl.isBlank()) {
            var suffix = "_" + configuration.getExternalSystemMode().name().toUpperCase();
            throw new IllegalStateException("Keycloak base URL is not configured. Set the environment variable KEYCLOAK_URL"
                    + suffix + " (or KEYCLOAK_URL) to the Keycloak base URL, e.g. http://localhost:8180, "
                    + "and start the Keycloak container before running these tests.");
        }
        return keycloakBaseUrl;
    }

    protected UseCaseDsl createUseCaseDsl(Configuration configuration) {
        return new UseCaseDsl(
                configuration.getExternalSystemMode(),
                configuration.getChannelMode(),
                channel -> createMyShopDriverForChannel(configuration, channel),
                () -> createErpDriver(configuration),
                () -> createClockDriver(configuration),
                () -> createTaxDriver(configuration),
                // Unchecked: the smoke check works without KEYCLOAK_URL; creating a user still requires it.
                () -> new KeycloakIdentityProviderDriver(configuration.getKeycloakBaseUrl()),
                () -> createOrderPlacedEventsDriver(configuration),
                () -> createPaymentDriver(configuration),
                () -> createCarrierDriver(configuration)
        );
    }

    /**
     * A stack with no Kafka broker (the cloud stacks: KAFKA_BOOTSTRAP_SERVERS_<MODE>=none) skips the tests that read the
     * order-placed topic; any other value, unreachable included, is consumed and fails the test when no event arrives.
     */
    private OrderPlacedEventsDriver createOrderPlacedEventsDriver(Configuration configuration) {
        var bootstrapServers = configuration.getKafkaBootstrapServers();
        if (NO_KAFKA.equals(bootstrapServers)) {
            Assumptions.abort("This stack has no Kafka broker (KAFKA_BOOTSTRAP_SERVERS=" + NO_KAFKA + "): the OrderPlaced event is not checked here.");
        }
        return new KafkaOrderPlacedEventsDriver(bootstrapServers);
    }

    private MyShopDriver createMyShopDriverForChannel(Configuration configuration, String channel) {
        if (ChannelType.UI.equals(channel)) {
            return new MyShopUiDriver(configuration.getMyShopUiBaseUrl(), BrowserLifecycleExtension.getBrowser(), configuration.getKeycloakBaseUrl());
        } else if (ChannelType.API.equals(channel)) {
            return new MyShopApiDriver(configuration.getMyShopApiBaseUrl(), configuration.getKeycloakBaseUrl());
        } else {
            throw new IllegalStateException("Unknown channel: " + channel);
        }
    }

    private ErpDriver createErpDriver(Configuration configuration) {
        return switch (configuration.getExternalSystemMode()) {
            case REAL -> new ErpRealDriver(configuration.getErpBaseUrl());
            case STUB -> new ErpStubDriver(configuration.getErpBaseUrl());
        };
    }

    private ClockDriver createClockDriver(Configuration configuration) {
        return switch (configuration.getExternalSystemMode()) {
            case REAL -> new ClockRealDriver();
            case STUB -> new ClockStubDriver(configuration.getClockBaseUrl());
        };
    }

    private TaxDriver createTaxDriver(Configuration configuration) {
        return switch (configuration.getExternalSystemMode()) {
            case REAL -> new TaxRealDriver(configuration.getTaxBaseUrl());
            case STUB -> new TaxStubDriver(configuration.getTaxBaseUrl());
        };
    }

    protected PaymentDriver createPaymentDriver(Configuration configuration) {
        return switch (configuration.getExternalSystemMode()) {
            case REAL -> new PaymentRealDriver(configuration.getPaymentBaseUrl());
            case STUB -> new PaymentStubDriver(configuration.getPaymentBaseUrl());
        };
    }

    protected CarrierDriver createCarrierDriver(Configuration configuration) {
        return switch (configuration.getExternalSystemMode()) {
            case REAL -> new CarrierRealDriver(configuration.getCarrierBaseUrl());
            case STUB -> new CarrierStubDriver(configuration.getCarrierBaseUrl());
        };
    }

    // The contract tests of an external system that has no scenario steps yet drive it directly.
    protected EmailDriver createEmailDriver(Configuration configuration) {
        return switch (configuration.getExternalSystemMode()) {
            case REAL -> new EmailRealDriver(configuration.getEmailBaseUrl());
            case STUB -> new EmailStubDriver(configuration.getEmailBaseUrl());
        };
    }
}
