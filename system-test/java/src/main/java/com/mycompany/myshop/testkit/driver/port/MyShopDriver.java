package com.mycompany.myshop.testkit.driver.port;

import com.mycompany.myshop.testkit.driver.port.shared.ActingUserSelector;
import com.mycompany.myshop.testkit.driver.port.dtos.error.SystemError;
import com.mycompany.myshop.testkit.driver.port.dtos.BrowseCatalogRequest;
import com.mycompany.myshop.testkit.driver.port.dtos.BrowseCatalogResponse;
import com.mycompany.myshop.testkit.driver.port.dtos.BrowseCouponsRequest;
import com.mycompany.myshop.testkit.driver.port.dtos.BrowseCustomersRequest;
import com.mycompany.myshop.testkit.driver.port.dtos.BrowseCustomersResponse;
import com.mycompany.myshop.testkit.driver.port.dtos.BrowseOrderHistoryRequest;
import com.mycompany.myshop.testkit.driver.port.dtos.BrowseOrderHistoryResponse;
import com.mycompany.myshop.testkit.driver.port.dtos.BrowseCouponsResponse;
import com.mycompany.myshop.testkit.driver.port.dtos.CancelOrderRequest;
import com.mycompany.myshop.testkit.driver.port.dtos.CancelOrderResponse;
import com.mycompany.myshop.testkit.driver.port.dtos.DeliverOrderRequest;
import com.mycompany.myshop.testkit.driver.port.dtos.DeliverOrderResponse;
import com.mycompany.myshop.testkit.driver.port.dtos.GoToMyShopRequest;
import com.mycompany.myshop.testkit.driver.port.dtos.GoToMyShopResponse;
import com.mycompany.myshop.testkit.driver.port.dtos.ManageCartRequest;
import com.mycompany.myshop.testkit.driver.port.dtos.ManageCartResponse;
import com.mycompany.myshop.testkit.driver.port.dtos.CheckOutRequest;
import com.mycompany.myshop.testkit.driver.port.dtos.CheckOutResponse;
import com.mycompany.myshop.testkit.driver.port.dtos.CheckAccessibilityRequest;
import com.mycompany.myshop.testkit.driver.port.dtos.CheckAccessibilityResponse;
import com.mycompany.myshop.testkit.driver.port.dtos.PlaceOrderRequest;
import com.mycompany.myshop.testkit.driver.port.dtos.PlaceOrderResponse;
import com.mycompany.myshop.testkit.driver.port.dtos.PublishCouponRequest;
import com.mycompany.myshop.testkit.driver.port.dtos.PublishCouponResponse;
import com.mycompany.myshop.testkit.driver.port.dtos.ShipOrderRequest;
import com.mycompany.myshop.testkit.driver.port.dtos.ShipOrderResponse;
import com.mycompany.myshop.testkit.driver.port.dtos.ViewOrderRequest;
import com.mycompany.myshop.testkit.driver.port.dtos.ViewOrderResponse;
import com.mycompany.myshop.testkit.driver.port.dtos.SignUpRequest;
import com.mycompany.myshop.testkit.driver.port.dtos.SignUpResponse;
import com.mycompany.myshop.testkit.driver.port.dtos.UpdateProfileRequest;
import com.mycompany.myshop.testkit.driver.port.dtos.ViewProfileRequest;
import com.mycompany.myshop.testkit.driver.port.dtos.ViewProfileResponse;
import com.mycompany.myshop.testkit.driver.port.dtos.ViewProductRequest;
import com.mycompany.myshop.testkit.driver.port.dtos.ViewProductResponse;
import com.mycompany.myshop.testkit.common.Result;

public interface MyShopDriver extends AutoCloseable, ActingUserSelector {
    Result<GoToMyShopResponse, SystemError> goToMyShop(GoToMyShopRequest request);

    Result<PlaceOrderResponse, SystemError> placeOrder(PlaceOrderRequest request);

    Result<CancelOrderResponse, SystemError> cancelOrder(CancelOrderRequest request);

    /** An admin hands a placed order to the carrier (UC-012); the UI has no Ship Order yet. */
    Result<ShipOrderResponse, SystemError> shipOrder(ShipOrderRequest request);

    Result<DeliverOrderResponse, SystemError> deliverOrder(DeliverOrderRequest request);

    Result<ViewOrderResponse, SystemError> viewOrder(ViewOrderRequest request);

    Result<BrowseOrderHistoryResponse, SystemError> browseOrderHistory(BrowseOrderHistoryRequest request);

    /** The customers who have placed orders (admin only); the UI offers them only inside the order history. */
    Result<BrowseCustomersResponse, SystemError> browseCustomers(BrowseCustomersRequest request);

    Result<PublishCouponResponse, SystemError> publishCoupon(PublishCouponRequest request);

    Result<BrowseCouponsResponse, SystemError> browseCoupons(BrowseCouponsRequest request);

    Result<ViewProfileResponse, SystemError> viewProfile(ViewProfileRequest request);

    Result<ViewProfileResponse, SystemError> updateProfile(UpdateProfileRequest request);

    /**
     * A visitor signs up (UC-013) through the shop's "Sign up" link and the identity provider's registration form,
     * creating the request's account (UI only).
     */
    Result<SignUpResponse, SystemError> signUp(SignUpRequest request);

    Result<BrowseCatalogResponse, SystemError> browseCatalog(BrowseCatalogRequest request);

    Result<ViewProductResponse, SystemError> viewProduct(ViewProductRequest request);

    Result<ManageCartResponse, SystemError> manageCart(ManageCartRequest request);

    /** Checks out the cart (UC-009); the cart lives in the browser, so only the UI channel can. */
    Result<CheckOutResponse, SystemError> checkOut(CheckOutRequest request);

    /** Runs axe on the page the last step left open (FT Step 4); only the UI channel has pages. */
    Result<CheckAccessibilityResponse, SystemError> checkAccessibility(CheckAccessibilityRequest request);
}
