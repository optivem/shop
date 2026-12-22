using Dsl.Port.When.Steps;

namespace Dsl.Port.When;

public interface IWhenStage
{
    IWhenPlaceOrder PlaceOrder();

    IWhenCancelOrder CancelOrder();

    /// <summary>The admin hands the order to the carrier (API only).</summary>
    IWhenShipOrder ShipOrder();

    /// <summary>The carrier delivers the order's shipment and says so when it is next asked.</summary>
    IWhenCarrierReportsDelivery CarrierReportsDelivery();

    IWhenDeliverOrder DeliverOrder();

    IWhenViewOrder ViewOrder();

    IWhenBrowseOrderHistory BrowseOrderHistory();

    IWhenBrowseCustomers BrowseCustomers();

    IWhenPublishCoupon PublishCoupon();

    IWhenBrowseCoupons BrowseCoupons();

    IWhenViewProfile ViewProfile();

    IWhenUpdateProfile UpdateProfile();

    IWhenBrowseCatalog BrowseCatalog();

    IWhenViewProduct ViewProduct();

    IWhenManageCart ManageCart();

    IWhenCheckOut CheckOut();
}
