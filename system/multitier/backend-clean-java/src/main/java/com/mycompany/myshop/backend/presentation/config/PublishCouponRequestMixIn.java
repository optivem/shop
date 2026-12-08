package com.mycompany.myshop.backend.presentation.config;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.OptBoolean;
import tools.jackson.databind.annotation.JsonDeserialize;

import java.time.Instant;

/**
 * Makes an empty string on a typed optional coupon field a malformed value instead of a missing one
 * (Jackson would otherwise coerce {@code ""} to {@code null}). Kept as a mix-in so the use case's
 * request stays free of Jackson.
 */
abstract class PublishCouponRequestMixIn {

    @JsonFormat(lenient = OptBoolean.FALSE)
    private Instant validFrom;

    @JsonFormat(lenient = OptBoolean.FALSE)
    private Instant validTo;

    @JsonDeserialize(using = NonBlankIntegerDeserializer.class)
    private Integer usageLimit;
}
