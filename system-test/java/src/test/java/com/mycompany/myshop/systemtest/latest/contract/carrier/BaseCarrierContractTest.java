package com.mycompany.myshop.systemtest.latest.contract.carrier;

import com.mycompany.myshop.systemtest.configuration.BaseConfigurableTest;
import com.mycompany.myshop.testkit.driver.port.external.carrier.CarrierDriver;
import com.mycompany.myshop.testkit.driver.port.external.carrier.dtos.CreateShipmentRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * What the Carrier promises: it creates a shipment with a tracking number and reports the shipment's status,
 * in transit until it is delivered. The simulator numbers its shipments itself; the stub is told the numbers and statuses.
 */
public abstract class BaseCarrierContractTest extends BaseConfigurableTest {
    private static final String STAGED_TRACKING_NUMBER = "TRK-000123";

    protected CarrierDriver driver;

    @BeforeEach
    void setUpDriver() {
        driver = createCarrierDriver(loadConfiguration());
    }

    @AfterEach
    void tearDownDriver() throws Exception {
        driver.close();
    }

    @Test
    void shouldBeAbleToGoToCarrier() {
        assertThat(driver.goToCarrier().isSuccess()).isTrue();
    }

    @Test
    void shouldCreateShipmentWithTrackingNumber() {
        driver.returnsShipmentCreated(STAGED_TRACKING_NUMBER).getValue();

        var result = driver.createShipment(shipmentFor("ORD-1001"));

        assertThat(result.isSuccess()).as("createShipment failed: %s", result.isFailure() ? result.getError() : "").isTrue();
        assertThat(result.getValue().getTrackingNumber()).isNotBlank();
        assertThat(result.getValue().getStatus()).isEqualTo("IN_TRANSIT");
    }

    @Test
    void shouldReturnTrackingOfShipmentInTransit() {
        var trackingNumber = createShipment();
        driver.returnsShipmentStatus(trackingNumber, "IN_TRANSIT").getValue();

        var result = driver.getShipment(trackingNumber);

        assertThat(result.isSuccess()).as("getShipment failed: %s", result.isFailure() ? result.getError() : "").isTrue();
        assertThat(result.getValue().getTrackingNumber()).isEqualTo(trackingNumber);
        assertThat(result.getValue().getStatus()).isEqualTo("IN_TRANSIT");
    }

    @Test
    void shouldReturnTrackingOfDeliveredShipment() {
        var trackingNumber = createShipment();
        driver.returnsShipmentStatus(trackingNumber, "DELIVERED").getValue();

        var result = driver.getShipment(trackingNumber);

        assertThat(result.isSuccess()).as("getShipment failed: %s", result.isFailure() ? result.getError() : "").isTrue();
        assertThat(result.getValue().getStatus()).isEqualTo("DELIVERED");
    }

    private String createShipment() {
        driver.returnsShipmentCreated(STAGED_TRACKING_NUMBER).getValue();
        return driver.createShipment(shipmentFor("ORD-1001")).getValue().getTrackingNumber();
    }

    private static CreateShipmentRequest shipmentFor(String orderNumber) {
        return CreateShipmentRequest.builder().orderNumber(orderNumber).build();
    }
}
