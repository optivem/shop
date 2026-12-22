package com.mycompany.myshop.api.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.mycompany.myshop.config.ProblemDetailSecurityHandlers;
import com.mycompany.myshop.config.SecurityConfig;
import com.mycompany.myshop.core.dtos.TrackOrderResponse;
import com.mycompany.myshop.core.dtos.external.CarrierShipmentStatus;
import com.mycompany.myshop.core.exceptions.CarrierUnavailableException;
import com.mycompany.myshop.core.exceptions.CarrierUnavailableException.Operation;
import com.mycompany.myshop.core.exceptions.NotExistValidationException;
import com.mycompany.myshop.core.exceptions.ValidationException;
import com.mycompany.myshop.core.services.IdempotentOrderService;
import com.mycompany.myshop.core.services.OrderService;
import com.mycompany.myshop.core.services.ProductService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** The shipping endpoints over HTTP: who may call them and what each outcome answers with. */
@WebMvcTest(OrderApiController.class)
@ActiveProfiles("test")
@Import({SecurityConfig.class, ProblemDetailSecurityHandlers.class})
class OrderShippingApiTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private OrderService orderService;

    @MockitoBean
    private IdempotentOrderService idempotentOrderService;

    // The storefront interceptor (StorefrontWebConfig) is part of every web slice.
    @MockitoBean
    private ProductService productService;

    @Test
    void adminCanShipAnOrder() throws Exception {
        mockMvc.perform(post("/api/orders/ORD-1/ship").with(role("ADMIN")))
            .andExpect(status().isNoContent());
        verify(orderService).shipOrder("ORD-1");
    }

    @Test
    void customerCannotShipAnOrder() throws Exception {
        mockMvc.perform(post("/api/orders/ORD-1/ship").with(role("CUSTOMER")))
            .andExpect(status().isForbidden());
        verify(orderService, never()).shipOrder(any());
    }

    @Test
    void shippingAnOrderThatIsNotPlacedIsUnprocessable() throws Exception {
        doThrow(new ValidationException("Order cannot be shipped in its current status"))
            .when(orderService).shipOrder("ORD-1");

        mockMvc.perform(post("/api/orders/ORD-1/ship").with(role("ADMIN")))
            .andExpect(status().isUnprocessableContent())
            .andExpect(jsonPath("$.detail").value("Order cannot be shipped in its current status"));
    }

    @Test
    void shippingWithTheCarrierDownIsServiceUnavailableWithoutTheCarriersDetails() throws Exception {
        doThrow(new CarrierUnavailableException(Operation.SHIPPING, "http://carrier.internal answered 500"))
            .when(orderService).shipOrder("ORD-1");

        mockMvc.perform(post("/api/orders/ORD-1/ship").with(role("ADMIN")))
            .andExpect(status().isServiceUnavailable())
            .andExpect(header().exists("Retry-After"))
            .andExpect(jsonPath("$.detail").value("Shipping is temporarily unavailable"));
    }

    @Test
    void trackingAnswersWithTheTrackingNumberAndTheShipmentStatus() throws Exception {
        when(orderService.trackOrder(eq("ORD-1"), any()))
            .thenReturn(new TrackOrderResponse("TRK-000001", CarrierShipmentStatus.IN_TRANSIT));

        mockMvc.perform(get("/api/orders/ORD-1/tracking").with(role("CUSTOMER")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.trackingNumber").value("TRK-000001"))
            .andExpect(jsonPath("$.status").value("IN_TRANSIT"));
    }

    @Test
    void trackingAnOrderWithoutAShipmentIsUnprocessable() throws Exception {
        when(orderService.trackOrder(eq("ORD-1"), any()))
            .thenThrow(new ValidationException("Order has no shipment to track"));

        mockMvc.perform(get("/api/orders/ORD-1/tracking").with(role("CUSTOMER")))
            .andExpect(status().isUnprocessableContent())
            .andExpect(jsonPath("$.detail").value("Order has no shipment to track"));
    }

    @Test
    void trackingAnotherCustomersOrderIsNotFound() throws Exception {
        when(orderService.trackOrder(eq("ORD-1"), any()))
            .thenThrow(new NotExistValidationException("Order ORD-1 does not exist."));

        mockMvc.perform(get("/api/orders/ORD-1/tracking").with(role("CUSTOMER")))
            .andExpect(status().isNotFound());
    }

    @Test
    void trackingWithTheCarrierDownIsServiceUnavailableWithoutTheCarriersDetails() throws Exception {
        when(orderService.trackOrder(eq("ORD-1"), any()))
            .thenThrow(new CarrierUnavailableException(Operation.TRACKING, "http://carrier.internal answered 500"));

        mockMvc.perform(get("/api/orders/ORD-1/tracking").with(role("ADMIN")))
            .andExpect(status().isServiceUnavailable())
            .andExpect(header().exists("Retry-After"))
            .andExpect(jsonPath("$.detail").value("Tracking is temporarily unavailable"));
    }

    private static RequestPostProcessor role(String role) {
        return jwt().authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }
}
