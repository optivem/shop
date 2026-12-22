package com.mycompany.myshop.testkit.dsl.core.scenario.when.steps;

import static com.mycompany.myshop.testkit.dsl.core.scenario.ScenarioDefaults.DEFAULT_ORDER_NUMBER;
import static com.mycompany.myshop.testkit.dsl.core.scenario.ScenarioDefaults.DEFAULT_TRACKING_NUMBER;

import com.mycompany.myshop.testkit.dsl.core.ScenarioDslImpl;
import com.mycompany.myshop.testkit.dsl.core.usecase.UseCaseDsl;
import com.mycompany.myshop.testkit.dsl.core.scenario.ExecutionResult;
import com.mycompany.myshop.testkit.dsl.core.scenario.ExecutionResultBuilder;
import com.mycompany.myshop.testkit.dsl.core.shared.VoidVerification;
import com.mycompany.myshop.testkit.dsl.port.ChannelMode;
import com.mycompany.myshop.testkit.dsl.port.when.steps.WhenShipOrder;

public class WhenShipOrderImpl extends BaseWhenStep<Void, VoidVerification> implements WhenShipOrder {
    private String orderNumber;
    private boolean carrierUnavailable;

    public WhenShipOrderImpl(UseCaseDsl app, ScenarioDslImpl scenario) {
        super(app, scenario);
        withOrderNumber(DEFAULT_ORDER_NUMBER);
    }

    public WhenShipOrderImpl withOrderNumber(String orderNumber) {
        this.orderNumber = orderNumber;
        return this;
    }

    @Override
    public WhenShipOrderImpl withCarrierUnavailable() {
        this.carrierUnavailable = true;
        return this;
    }

    @Override
    protected ExecutionResult<Void, VoidVerification> execute(UseCaseDsl app) {
        if (carrierUnavailable) {
            app.carrier().returnsUnavailable()
                    .execute()
                    .shouldSucceed();
        } else {
            app.carrier().returnsShipmentCreated()
                    .orderNumber(orderNumber)
                    .trackingNumber(DEFAULT_TRACKING_NUMBER + "-" + orderNumber)
                    .execute()
                    .shouldSucceed();
        }
        var result = app.myShop(ChannelMode.DYNAMIC).shipOrder()
                .orderNumber(orderNumber)
                .execute();

        return new ExecutionResultBuilder<Void, VoidVerification>(result)
                .orderNumber(orderNumber)
                .build();
    }
}
