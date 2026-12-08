package com.mycompany.myshop.controllers.api;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.mycompany.myshop.api.controller.CouponApiController;
import com.mycompany.myshop.api.exception.GlobalExceptionHandler;
import com.mycompany.myshop.core.services.CouponService;
import com.mycompany.myshop.core.services.ProductService;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * An empty string on a typed optional coupon field (a date or a number) is a malformed value, not a
 * missing one: publish answers with a validation problem naming the field.
 */
@WebMvcTest(CouponApiController.class)
@AutoConfigureMockMvc(addFilters = false)
@ActiveProfiles("test")
@Import(GlobalExceptionHandler.class)
class PublishCouponTypedFieldTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private CouponService couponService;

    // The storefront interceptor (StorefrontWebConfig) is part of every web slice.
    @MockitoBean
    private ProductService productService;

    @ParameterizedTest
    @CsvSource({
        "validFrom, Valid from must be a valid date-time",
        "validTo, Valid to must be a valid date-time",
        "usageLimit, Usage limit must be an integer"
    })
    void publishRejectsAnEmptyStringForATypedField(String field, String message) throws Exception {
        mockMvc.perform(post("/api/coupons")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"EMPTY-" + field + "\",\"discountRate\":\"0.10\",\"" + field + "\":\"\"}"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.errors[0].field").value(field))
                .andExpect(jsonPath("$.errors[0].message").value(message));
    }

    @org.junit.jupiter.api.Test
    void publishStillAcceptsWellFormedTypedFieldsAndAbsentOnes() throws Exception {
        mockMvc.perform(post("/api/coupons")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"OK\",\"discountRate\":\"0.10\",\"validFrom\":\"2024-06-01T00:00:00Z\","
                                + "\"validTo\":\"2024-08-31T23:59:59Z\",\"usageLimit\":\"5\"}"))
                .andExpect(status().is2xxSuccessful());
        mockMvc.perform(post("/api/coupons")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"OK2\",\"discountRate\":0.10,\"validFrom\":null,\"usageLimit\":7}"))
                .andExpect(status().is2xxSuccessful());
    }
}
