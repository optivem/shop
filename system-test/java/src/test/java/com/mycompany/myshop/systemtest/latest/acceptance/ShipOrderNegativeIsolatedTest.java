package com.mycompany.myshop.systemtest.latest.acceptance;

import com.mycompany.myshop.systemtest.latest.acceptance.base.BaseAcceptanceTest;
import com.mycompany.myshop.testkit.channel.ChannelType;
import com.mycompany.myshop.testkit.common.domain.OrderStatus;
import com.optivem.testing.Channel;
import com.optivem.testing.Isolated;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.TestTemplate;

@Isolated("takes the shared carrier stub down; parallel runs that ship orders would clash on it")
class ShipOrderNegativeIsolatedTest extends BaseAcceptanceTest {
    @Tag("UC-012.11")
    @TestTemplate
    @Channel({ChannelType.UI, ChannelType.API})
    void shouldKeepTheOrderPlacedWhenTheCarrierIsUnavailable() {
        scenario
                .given().order()
                    .placedByCustomer()
                .and().loggedInAsAdmin()
                .when().shipOrder()
                    .withCarrierUnavailable()
                .then().shouldFail()
                    .errorMessage("Shipping is temporarily unavailable")
                .and().order()
                    .hasStatus(OrderStatus.PLACED)
                    .hasNoTrackingNumber();
    }
}
