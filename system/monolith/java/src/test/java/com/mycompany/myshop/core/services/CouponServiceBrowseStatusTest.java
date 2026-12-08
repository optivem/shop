package com.mycompany.myshop.core.services;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.mycompany.myshop.core.entities.Coupon;
import com.mycompany.myshop.core.repositories.CouponRepository;
import com.mycompany.myshop.core.services.external.ClockGateway;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class CouponServiceBrowseStatusTest {

    private static final Instant NOW = Instant.parse("2025-06-15T12:00:00Z");

    @Mock
    private CouponRepository couponRepository;

    @Mock
    private ClockGateway clockGateway;

    @InjectMocks
    private CouponService couponService;

    private static Coupon coupon(String code, String validFrom, String validTo, Integer usageLimit, int usedCount) {
        return new Coupon(code, new BigDecimal("0.10"),
                validFrom == null ? null : Instant.parse(validFrom),
                validTo == null ? null : Instant.parse(validTo), usageLimit, usedCount);
    }

    @Test
    void browseWorksOutEachStatusAgainstTheClockTime() {
        when(clockGateway.getCurrentTime()).thenReturn(NOW);
        when(couponRepository.count()).thenReturn(5L);
        when(couponRepository.findPage(any())).thenReturn(List.of(
                coupon("ACTIVE", null, null, null, 0),
                coupon("FUTURE", "2099-01-01T00:00:00Z", null, null, 0),
                coupon("PAST", "2000-01-01T00:00:00Z", "2000-12-31T23:59:59Z", null, 0),
                coupon("USED-UP", null, null, 2, 2),
                coupon("EXPIRED-AND-USED-UP", null, "2000-12-31T23:59:59Z", 1, 1)));

        var statuses = couponService.browseCoupons(1, 10).getCoupons().stream()
                .map(c -> c.getCode() + "=" + c.getStatus())
                .toList();

        assertThat(statuses).containsExactly(
                "ACTIVE=Active",
                "FUTURE=Not Yet Valid",
                "PAST=Expired",
                "USED-UP=Limit Reached",
                "EXPIRED-AND-USED-UP=Expired");
    }

    @Test
    void browseFallsBackToTheServerTimeWhenTheClockIsUnreachable() {
        when(clockGateway.getCurrentTime()).thenThrow(new IllegalStateException("Clock down"));
        when(couponRepository.count()).thenReturn(1L);
        when(couponRepository.findPage(any())).thenReturn(List.of(coupon("ACTIVE", null, null, null, 0)));

        assertThat(couponService.browseCoupons(1, 10).getCoupons().get(0).getStatus()).isEqualTo("Active");
    }
}
