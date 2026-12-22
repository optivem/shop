package com.mycompany.myshop.systemtest.latest.acceptance;

import com.mycompany.myshop.systemtest.latest.acceptance.base.BaseAcceptanceTest;
import com.mycompany.myshop.testkit.channel.ChannelType;
import com.mycompany.myshop.testkit.common.domain.OrderStatus;
import com.optivem.testing.Channel;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.TestTemplate;

class TrackOrderPositiveTest extends BaseAcceptanceTest {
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
}
