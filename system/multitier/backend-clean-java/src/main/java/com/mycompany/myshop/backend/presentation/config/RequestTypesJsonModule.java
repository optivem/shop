package com.mycompany.myshop.backend.presentation.config;

import com.mycompany.myshop.backend.usecases.commands.coupon.PublishCouponRequest;
import com.mycompany.myshop.backend.usecases.commands.order.PlaceOrderRequest;
import org.springframework.stereotype.Component;
import tools.jackson.databind.module.SimpleModule;

/** Request-side Jackson rules that the use case requests must not carry themselves. */
@Component
public class RequestTypesJsonModule extends SimpleModule {

    public RequestTypesJsonModule() {
        super("RequestTypesJsonModule");
        setMixInAnnotation(PublishCouponRequest.class, PublishCouponRequestMixIn.class);
        setMixInAnnotation(PlaceOrderRequest.class, PlaceOrderRequestMixIn.class);
    }
}
