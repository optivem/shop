package com.mycompany.myshop.systemtest.latest.e2e;

import com.mycompany.myshop.systemtest.latest.e2e.base.BaseE2eTest;
import com.mycompany.myshop.testkit.channel.ChannelType;
import com.mycompany.myshop.testkit.common.domain.OrderStatus;
import com.optivem.testing.Channel;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.TestTemplate;

// The carrier side runs for real here: the carrier numbers the shipment itself and is told that it was delivered.
class TrackOrderPositiveTest extends BaseE2eTest {
    @Tag("UC-012.1")
    @TestTemplate
    @Channel({ChannelType.UI, ChannelType.API})
    void shouldBeShippedWithTheCarriersTrackingNumber() {
        scenario
                .given().order()
                    .placedByCustomer()
                .and().loggedInAsAdmin()
                .when().shipOrder()
                .then().shouldSucceed()
                .and().order()
                    .hasStatus(OrderStatus.SHIPPED)
                    .hasTrackingNumberFromCarrier();
    }

    @Tag("UC-015.3")
    @TestTemplate
    @Channel({ChannelType.UI, ChannelType.API})
    void shouldBeDeliveredWhenTheCarrierReportsDelivery() {
        scenario
                .given().order()
                    .placedByCustomer()
                    .withStatus(OrderStatus.SHIPPED)
                .and().loggedInAsCustomer()
                .when().carrierReportsDelivery()
                .then().shouldSucceed()
                .and().order()
                    .hasStatus(OrderStatus.DELIVERED)
                    .hasTrackingNumberFromCarrier();
    }

    @Tag("UC-002.4")
    @Tag("UC-002.5")
    @TestTemplate
    @Channel({ChannelType.UI, ChannelType.API})
    void shouldShowTheTrackingNumberAndStatusOfAShippedOrder() {
        scenario
                .given().order()
                    .placedByCustomer()
                    .withStatus(OrderStatus.SHIPPED)
                .and().loggedInAsCustomer()
                .when().viewOrder()
                .then().shouldSucceed()
                .and().order()
                    .hasStatus(OrderStatus.SHIPPED)
                    .hasTrackingNumberFromCarrier();
    }

    // No message check: this suite runs on the real clock, and in the December 31 blackout the refusal reads differently.
    @Tag("UC-003.8")
    @TestTemplate
    @Channel({ChannelType.API})
    void shouldNotCancelShippedOrder() {
        scenario
                .given().order()
                    .withStatus(OrderStatus.SHIPPED)
                .when().cancelOrder()
                .then().shouldFail()
                .and().order()
                    .hasStatus(OrderStatus.SHIPPED);
    }
}
