using Common;
using Driver.Port.Dtos;
using Driver.Port.Dtos.Error;
using Driver.Port.Shared;

namespace Driver.Port;

public interface IMyShopDriver : IAsyncDisposable, IActingUserSelector
{
    Task<Result<GoToMyShopResponse, SystemError>> GoToMyShopAsync(GoToMyShopRequest request);
    Task<Result<PlaceOrderResponse, SystemError>> PlaceOrderAsync(PlaceOrderRequest request);
    Task<Result<CancelOrderResponse, SystemError>> CancelOrderAsync(CancelOrderRequest request);
    /// <summary>An admin hands a placed order to the carrier (UC-012); the UI has no Ship Order yet.</summary>
    Task<Result<ShipOrderResponse, SystemError>> ShipOrderAsync(ShipOrderRequest request);
    Task<Result<DeliverOrderResponse, SystemError>> DeliverOrderAsync(DeliverOrderRequest request);
    Task<Result<ViewOrderResponse, SystemError>> ViewOrderAsync(ViewOrderRequest request);
    Task<Result<BrowseOrderHistoryResponse, SystemError>> BrowseOrderHistoryAsync(BrowseOrderHistoryRequest request);
    /// <summary>The customers who have placed orders (admin only); the UI offers them only inside the order history.</summary>
    Task<Result<BrowseCustomersResponse, SystemError>> BrowseCustomersAsync(BrowseCustomersRequest request);
    Task<Result<PublishCouponResponse, SystemError>> PublishCouponAsync(PublishCouponRequest request);
    Task<Result<BrowseCouponsResponse, SystemError>> BrowseCouponsAsync(BrowseCouponsRequest request);
    Task<Result<ViewProfileResponse, SystemError>> ViewProfileAsync(ViewProfileRequest request);
    Task<Result<ViewProfileResponse, SystemError>> UpdateProfileAsync(UpdateProfileRequest request);

    /// <summary>
    /// A visitor signs up (UC-013) through the shop's "Sign up" link and the identity provider's registration form,
    /// creating the request's account (UI only).
    /// </summary>
    Task<Result<SignUpResponse, SystemError>> SignUpAsync(SignUpRequest request);

    Task<Result<BrowseCatalogResponse, SystemError>> BrowseCatalogAsync(BrowseCatalogRequest request);
    Task<Result<ViewProductResponse, SystemError>> ViewProductAsync(ViewProductRequest request);
    Task<Result<ManageCartResponse, SystemError>> ManageCartAsync(ManageCartRequest request);

    /// <summary>Checks out the cart (UC-009); the cart lives in the browser, so only the UI channel can.</summary>
    Task<Result<CheckOutResponse, SystemError>> CheckOutAsync(CheckOutRequest request);

    /// <summary>Runs axe on the page the last step left open (FT Step 4); only the UI channel has pages.</summary>
    Task<Result<CheckAccessibilityResponse, SystemError>> CheckAccessibilityAsync(CheckAccessibilityRequest request);
}

