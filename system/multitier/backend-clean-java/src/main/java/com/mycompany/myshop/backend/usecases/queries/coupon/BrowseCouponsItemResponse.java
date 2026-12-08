package com.mycompany.myshop.backend.usecases.queries.coupon;

import java.math.BigDecimal;
import java.time.Instant;

// One row of the coupon list, exactly as the coupons table holds it.
//
// Same rule as BrowseOrderHistoryItemResponse: no value objects, no Guard. Here the second
// argument is the stronger one — Coupon's constructor rejects a discountRate of
// zero, so on the domain path a single bad row makes the whole list endpoint fail. A read model
// reports what is stored; it does not re-litigate how it got there.
public record BrowseCouponsItemResponse(
        String code,
        BigDecimal discountRate,
        Instant validFrom,
        Instant validTo,
        Integer usageLimit,
        Integer usedCount,
        // Active, Not Yet Valid, Expired or Limit Reached. Not stored: the reader leaves it null and
        // BrowseCoupons works it out against the Clock's time.
        String status) {

    public BrowseCouponsItemResponse withStatus(Instant now) {
        return new BrowseCouponsItemResponse(
                code, discountRate, validFrom, validTo, usageLimit, usedCount, statusAt(now));
    }

    // Not Yet Valid before the valid-from time, Expired after the valid-to time, Limit Reached once
    // the used count has reached the usage limit, otherwise Active.
    private String statusAt(Instant now) {
        if (validFrom != null && now.isBefore(validFrom)) {
            return "Not Yet Valid";
        }
        if (validTo != null && now.isAfter(validTo)) {
            return "Expired";
        }
        if (usageLimit != null && usedCount >= usageLimit) {
            return "Limit Reached";
        }
        return "Active";
    }
}
