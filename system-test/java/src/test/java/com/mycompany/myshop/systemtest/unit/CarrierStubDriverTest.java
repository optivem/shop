package com.mycompany.myshop.systemtest.unit;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.mycompany.myshop.testkit.driver.adapter.external.carrier.CarrierStubDriver;
import com.mycompany.myshop.testkit.driver.port.external.carrier.dtos.CreateShipmentRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;

/** Scenarios run in parallel against one carrier stub, so what one stages must not change another's answers. */
@Tag("unit")
class CarrierStubDriverTest {
    private WireMockServer server;
    private CarrierStubDriver driver;
    private CarrierStubDriver otherDriver;

    @BeforeEach
    void setUp() {
        server = new WireMockServer(wireMockConfig().dynamicPort());
        server.start();
        driver = new CarrierStubDriver(server.baseUrl() + "/carrier");
        otherDriver = new CarrierStubDriver(server.baseUrl() + "/carrier");
    }

    @AfterEach
    void tearDown() {
        driver.close();
        otherDriver.close();
        server.stop();
    }

    @Test
    void eachOrderGetsItsOwnShipment() {
        driver.returnsShipmentCreatedFor("ORD-1", "TRK-1").getValue();
        otherDriver.returnsShipmentCreatedFor("ORD-2", "TRK-2").getValue();

        assertThat(trackingNumberOfShipmentFor("ORD-1")).isEqualTo("TRK-1");
        assertThat(trackingNumberOfShipmentFor("ORD-2")).isEqualTo("TRK-2");
    }

    @Test
    void aDeliveryChangesOnlyItsOwnShipmentAndKeepsItsOrder() {
        driver.returnsShipmentCreatedFor("ORD-1", "TRK-1").getValue();
        otherDriver.returnsShipmentCreatedFor("ORD-2", "TRK-2").getValue();

        driver.returnsShipmentStatus("TRK-1", "DELIVERED").getValue();

        var delivered = driver.getShipment("TRK-1").getValue();
        assertThat(delivered.getStatus()).isEqualTo("DELIVERED");
        assertThat(delivered.getOrderNumber()).isEqualTo("ORD-1");
        assertThat(driver.getShipment("TRK-2").getValue().getStatus()).isEqualTo("IN_TRANSIT");
    }

    private String trackingNumberOfShipmentFor(String orderNumber) {
        var request = CreateShipmentRequest.builder().orderNumber(orderNumber).build();
        return driver.createShipment(request).getValue().getTrackingNumber();
    }
}
