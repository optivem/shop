package com.mycompany.myshop.systemtest.latest.acceptance;

import com.mycompany.myshop.systemtest.latest.acceptance.base.BaseAcceptanceTest;
import com.mycompany.myshop.testkit.channel.ChannelType;
import com.mycompany.myshop.testkit.common.domain.OrderStatus;
import com.optivem.testing.Channel;
import com.optivem.testing.DataSource;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.TestTemplate;

import static com.mycompany.myshop.systemtest.commons.constants.ErrorMessages.PERMISSION_DENIED;

class ShipOrderNegativeTest extends BaseAcceptanceTest {
    @Tag("UC-012.9")
    @TestTemplate
    @Channel({ChannelType.API})
    @DataSource({"CANCELLED"})
    @DataSource({"SHIPPED"})
    @DataSource({"DELIVERED"})
    void shouldNotShipOrderThatIsNotPlaced(String status) {
        scenario
                .given().order()
                    .placedByCustomer()
                    .withStatus(status)
                .and().loggedInAsAdmin()
                .when().shipOrder()
                .then().shouldFail()
                    .errorMessage("Order cannot be shipped in its current status")
                .and().order()
                    .hasStatus(OrderStatus.valueOf(status));
    }

    @Tag("UC-012.9")
    @TestTemplate
    @Channel(ChannelType.UI)
    @DataSource({"CANCELLED"})
    @DataSource({"DELIVERED"})
    void shouldNotOfferToShipAnOrderThatIsNotPlaced(String status) {
        scenario
                .given().order()
                    .placedByCustomer()
                    .withStatus(status)
                .and().loggedInAsAdmin()
                .when().viewOrder()
                .then().shouldSucceed()
                .and().order()
                    .doesNotOfferShipOrder();
    }

    @Tag("UC-012.10")
    @TestTemplate
    @Channel({ChannelType.UI, ChannelType.API})
    void customerShouldNotBeAbleToShipOrder() {
        scenario
                .given().order()
                    .placedByCustomer()
                .and().loggedInAsCustomer()
                .when().shipOrder()
                .then().shouldFail()
                    .errorMessage(PERMISSION_DENIED)
                .and().order()
                    .hasStatus(OrderStatus.PLACED);
    }

    @Tag("UC-012.10")
    @TestTemplate
    @Channel(ChannelType.UI)
    void customerShouldNotBeOfferedShipOrder() {
        scenario
                .given().order()
                    .placedByCustomer()
                .and().loggedInAsCustomer()
                .when().viewOrder()
                .then().shouldSucceed()
                .and().order()
                    .doesNotOfferShipOrder();
    }

    @Tag("UC-012.12")
    @TestTemplate
    @Channel(ChannelType.UI)
    void shouldOfferNeitherShipNorCancelOnceTheOrderIsShipped() {
        scenario
                .given().order()
                    .placedByCustomer()
                    .withStatus(OrderStatus.SHIPPED)
                .and().loggedInAsAdmin()
                .when().viewOrder()
                .then().shouldSucceed()
                .and().order()
                    .doesNotOfferShipOrder()
                    .doesNotOfferCancelOrder();
    }

    @Tag("UC-012.13")
    @TestTemplate
    @Channel({ChannelType.API})
    void shouldNotShipNonExistentOrder() {
        scenario
                .given().loggedInAsAdmin()
                .when().shipOrder()
                    .withOrderNumber("NON-EXISTENT-ORDER-99999")
                .then().shouldFail()
                    .errorMessage("Order NON-EXISTENT-ORDER-99999 does not exist.");
    }
}
