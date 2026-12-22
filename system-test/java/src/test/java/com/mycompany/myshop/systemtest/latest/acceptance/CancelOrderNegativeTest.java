package com.mycompany.myshop.systemtest.latest.acceptance;

import com.mycompany.myshop.systemtest.latest.acceptance.base.BaseAcceptanceTest;
import com.mycompany.myshop.testkit.channel.ChannelType;
import com.mycompany.myshop.testkit.common.domain.OrderStatus;
import com.optivem.testing.Channel;
import com.optivem.testing.DataSource;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.TestTemplate;

import static com.mycompany.myshop.testkit.dsl.core.scenario.ScenarioDefaults.DEFAULT_ORDER_NUMBER;

class CancelOrderNegativeTest extends BaseAcceptanceTest {
    @Tag("UC-003.6")
    @TestTemplate
    @Channel({ChannelType.API})
    @DataSource({"NON-EXISTENT-ORDER-99999", "Order NON-EXISTENT-ORDER-99999 does not exist."})
    @DataSource({"NON-EXISTENT-ORDER-88888", "Order NON-EXISTENT-ORDER-88888 does not exist."})
    @DataSource({"NON-EXISTENT-ORDER-77777", "Order NON-EXISTENT-ORDER-77777 does not exist."})
    void shouldNotCancelNonExistentOrder(String orderNumber, String expectedErrorMessage) {
        scenario
                .when().cancelOrder()
                    .withOrderNumber(orderNumber)
                .then().shouldFail()
                    .errorMessage(expectedErrorMessage);
    }

    @Tag("UC-003.7")
    @TestTemplate
    @Channel({ChannelType.API})
    void shouldNotCancelAlreadyCancelledOrder() {
        scenario
                .given().order()
                    .withStatus(OrderStatus.CANCELLED)
                .when().cancelOrder()
                .then().shouldFail()
                    .errorMessage("Order has already been cancelled");
    }

    @Tag("UC-003.8")
    @TestTemplate
    @Channel({ChannelType.API})
    void shouldNotCancelDeliveredOrder() {
        scenario
                .given().order()
                    .withStatus(OrderStatus.DELIVERED)
                .when().cancelOrder()
                .then().shouldFail()
                    .errorMessage("Order cannot be cancelled in its current status");
    }

    @Tag("UC-003.8")
    @TestTemplate
    @Channel({ChannelType.API})
    void shouldNotCancelShippedOrder() {
        scenario
                .given().order()
                    .withStatus(OrderStatus.SHIPPED)
                .when().cancelOrder()
                .then().shouldFail()
                    .errorMessage("Order cannot be cancelled in its current status")
                .and().order()
                    .hasStatus(OrderStatus.SHIPPED);
    }

    @Tag("UC-003.6")
    @TestTemplate
    @Channel({ChannelType.API})
    void cannotCancelNonExistentOrder() {
        scenario
                .when().cancelOrder()
                    .withOrderNumber("non-existent-order-12345")
                .then().shouldFail()
                    .errorMessage("Order non-existent-order-12345 does not exist.");
    }

    @Tag("UC-003.6")
    @TestTemplate
    @Channel({ChannelType.API})
    void customerShouldNotBeAbleToCancelAnotherCustomersOrder() {
        scenario
                .given().order()
                    .placedByCustomer("B")
                .and().loggedInAsCustomer("A")
                .when().cancelOrder()
                .then().shouldFail()
                    .errorMessage("Order " + DEFAULT_ORDER_NUMBER + " does not exist.");
    }

    @Tag("UC-003.2")
    @TestTemplate
    @Channel(ChannelType.UI)
    @DataSource({"CANCELLED"})
    @DataSource({"DELIVERED"})
    void shouldNotOfferToCancelAnOrderThatIsNoLongerPlaced(String status) {
        scenario
                .given().order()
                    .withStatus(status)
                .when().viewOrder()
                .then().shouldSucceed()
                .and().order()
                    .doesNotOfferCancelOrder();
    }
}
