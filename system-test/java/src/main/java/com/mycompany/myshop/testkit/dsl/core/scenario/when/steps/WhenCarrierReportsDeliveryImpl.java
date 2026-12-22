package com.mycompany.myshop.testkit.dsl.core.scenario.when.steps;

import static com.mycompany.myshop.testkit.dsl.core.scenario.ScenarioDefaults.DEFAULT_ORDER_NUMBER;

import com.mycompany.myshop.testkit.dsl.core.ScenarioDslImpl;
import com.mycompany.myshop.testkit.dsl.core.usecase.UseCaseDsl;
import com.mycompany.myshop.testkit.dsl.core.scenario.ExecutionResult;
import com.mycompany.myshop.testkit.dsl.core.scenario.ExecutionResultBuilder;
import com.mycompany.myshop.testkit.dsl.core.shared.VoidVerification;
import com.mycompany.myshop.testkit.dsl.port.ChannelMode;
import com.mycompany.myshop.testkit.dsl.port.when.steps.WhenCarrierReportsDelivery;

public class WhenCarrierReportsDeliveryImpl extends BaseWhenStep<Void, VoidVerification> implements WhenCarrierReportsDelivery {
    private String orderNumber;

    public WhenCarrierReportsDeliveryImpl(UseCaseDsl app, ScenarioDslImpl scenario) {
        super(app, scenario);
        withOrderNumber(DEFAULT_ORDER_NUMBER);
    }

    public WhenCarrierReportsDeliveryImpl withOrderNumber(String orderNumber) {
        this.orderNumber = orderNumber;
        return this;
    }

    @Override
    protected ExecutionResult<Void, VoidVerification> execute(UseCaseDsl app) {
        // The admin's view, on the API: it can read any customer's order, and only the API shows the tracking number.
        var order = app.actingAs(app.admin(), () -> app.myShop(ChannelMode.STATIC).viewOrder()
                .orderNumber(orderNumber)
                .execute()
                .successResponse());

        var result = app.carrier().reportsDelivered()
                .trackingNumber(order.getTrackingNumber())
                .execute();

        return new ExecutionResultBuilder<Void, VoidVerification>(result)
                .orderNumber(orderNumber)
                .build();
    }
}
