package com.mycompany.myshop.controllers.web;

import com.mycompany.myshop.core.services.CouponService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class AdminCouponsController {

    private final CouponService couponService;

    public AdminCouponsController(CouponService couponService) {
        this.couponService = couponService;
    }

    /**
     * The coupon table's Status column is worked out against the Clock's time, read once as the page renders; when the
     * Clock can't be reached the page still opens and the status falls back to the browser's time.
     */
    @GetMapping("/admin-coupons")
    public String adminCoupons(Model model) {
        model.addAttribute("clockNow", readClockNow());
        return "admin-coupons";
    }

    private String readClockNow() {
        try {
            return couponService.getCurrentTime().toString();
        } catch (RuntimeException e) {
            return null;
        }
    }
}
