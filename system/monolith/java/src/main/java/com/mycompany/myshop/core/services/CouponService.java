package com.mycompany.myshop.core.services;

import com.mycompany.myshop.core.dtos.BrowseCouponsResponse;
import com.mycompany.myshop.core.entities.Coupon;
import com.mycompany.myshop.core.exceptions.ValidationException;
import com.mycompany.myshop.core.repositories.CouponRepository;
import com.mycompany.myshop.core.services.external.ClockGateway;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

@Service
public class CouponService {

    private static final Logger log = LoggerFactory.getLogger(CouponService.class);

    private static final String FIELD_COUPON_CODE = "couponCode";
    private static final String FIELD_VALID_TO = "validTo";
    private static final String MSG_VALID_TO_BEFORE_VALID_FROM = "Valid to must not be before valid from";
    private static final String MSG_COUPON_DOES_NOT_EXIST = "Coupon code %s does not exist";
    private static final String MSG_COUPON_NOT_YET_VALID = "Coupon code %s is not yet valid";
    private static final String MSG_COUPON_EXPIRED = "Coupon code %s has expired";
    private static final String MSG_COUPON_USAGE_LIMIT_REACHED = "Coupon code %s has exceeded its usage limit";
    private static final String MSG_COUPON_CODE_ALREADY_EXISTS = "Coupon code %s already exists";

    private final CouponRepository couponRepository;
    private final ClockGateway clockGateway;

    public CouponService(CouponRepository couponRepository, ClockGateway clockGateway) {
        this.couponRepository = couponRepository;
        this.clockGateway = clockGateway;
    }

    /** The Clock's time, which coupon validity is judged against (the coupon page's Status column too). */
    public Instant getCurrentTime() {
        return clockGateway.getCurrentTime();
    }

    public BigDecimal getDiscount(String couponCode) {
        // No coupon provided, no discount
        if (couponCode == null || couponCode.trim().isEmpty()) {
            return BigDecimal.ZERO;
        }

        var optionalCoupon = couponRepository.findByCode(couponCode);

        if (optionalCoupon.isEmpty()) {
            throwCouponValidationException(MSG_COUPON_DOES_NOT_EXIST, couponCode);
        }

        var coupon = optionalCoupon.get();
        var now = clockGateway.getCurrentTime();

        // If validFrom is set and current time is before it, coupon is not yet valid
        if (coupon.getValidFrom() != null && now.isBefore(coupon.getValidFrom())) {
            throwCouponValidationException(MSG_COUPON_NOT_YET_VALID, couponCode);
        }

        // If validTo is set and current time is after it, coupon has expired
        if (coupon.getValidTo() != null && now.isAfter(coupon.getValidTo())) {
            throwCouponValidationException(MSG_COUPON_EXPIRED, couponCode);
        }

        // Check usage limit only if it's set (not null)
        if (coupon.getUsageLimit() != null && coupon.getUsedCount() >= coupon.getUsageLimit()) {
            throwCouponValidationException(MSG_COUPON_USAGE_LIMIT_REACHED, couponCode);
        }

        return coupon.getDiscountRate();
    }

    @Transactional
    public void incrementUsageCount(String couponCode) {
        if (couponRepository.incrementUsedCountIfBelowLimit(couponCode) == 0) {
            throwCouponValidationException(MSG_COUPON_USAGE_LIMIT_REACHED, couponCode);
        }
    }

    public Coupon createCoupon(String couponCode, BigDecimal discountRate, Instant validFrom, Instant validTo, Integer usageLimit) {
        if (validFrom != null && validTo != null && validTo.isBefore(validFrom)) {
            throw new ValidationException(FIELD_VALID_TO, MSG_VALID_TO_BEFORE_VALID_FROM);
        }

        if (couponRepository.findByCode(couponCode).isPresent()) {
            throwCouponValidationException(MSG_COUPON_CODE_ALREADY_EXISTS, couponCode);
        }

        // If usageLimit is null, set to unlimited (Integer.MAX_VALUE)
        int limit = usageLimit != null ? usageLimit : Integer.MAX_VALUE;
        var coupon = new Coupon(couponCode, discountRate, validFrom, validTo, limit, 0);
        return couponRepository.save(coupon);
    }

    @Transactional(readOnly = true)
    public BrowseCouponsResponse browseCoupons(Integer page, Integer size) {
        var pageSpec = PageSpec.of(page, size);
        var totalElements = couponRepository.count();
        List<Coupon> window = pageSpec.reaches(totalElements)
                ? couponRepository.findPage(pageSpec.toPageable())
                : List.of();

        var now = currentTimeOrOwn();
        var items = window.stream()
                .map(coupon -> {
                    var item = new BrowseCouponsResponse.BrowseCouponsItemResponse();
                    item.setCode(coupon.getCode());
                    item.setDiscountRate(coupon.getDiscountRate());
                    item.setValidFrom(coupon.getValidFrom());
                    item.setValidTo(coupon.getValidTo());
                    item.setUsageLimit(coupon.getUsageLimit());
                    item.setUsedCount(coupon.getUsedCount());
                    item.setStatus(statusOf(coupon, now));
                    return item;
                })
                .toList();

        var result = new BrowseCouponsResponse();
        result.setCoupons(items);
        result.setPage(pageSpec.page());
        result.setSize(pageSpec.size());
        result.setTotalElements(totalElements);
        result.setTotalPages(pageSpec.totalPages(totalElements));
        return result;
    }

    /** The Clock's time; this server's own when the Clock can't be reached, as the coupon page falls back to the browser's. */
    private Instant currentTimeOrOwn() {
        try {
            return clockGateway.getCurrentTime();
        } catch (RuntimeException e) {
            log.warn("Coupon status: the Clock is unreachable, using the server's time: {}", e.getMessage());
            return Instant.now();
        }
    }

    /** Not Yet Valid before the valid-from time, Expired after the valid-to time, Limit Reached once used up, else Active. */
    private static String statusOf(Coupon coupon, Instant now) {
        if (coupon.getValidFrom() != null && now.isBefore(coupon.getValidFrom())) {
            return "Not Yet Valid";
        }
        if (coupon.getValidTo() != null && now.isAfter(coupon.getValidTo())) {
            return "Expired";
        }
        if (coupon.getUsageLimit() != null && coupon.getUsedCount() >= coupon.getUsageLimit()) {
            return "Limit Reached";
        }
        return "Active";
    }

    private void throwCouponValidationException(String messageFormat, String couponCode) {
        throw new ValidationException(FIELD_COUPON_CODE, String.format(messageFormat, couponCode));
    }
}
