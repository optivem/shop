package com.mycompany.myshop.testkit.dsl.port.when;

import com.mycompany.myshop.testkit.dsl.port.when.steps.WhenBrowseCatalog;
import com.mycompany.myshop.testkit.dsl.port.when.steps.WhenBrowseCoupons;
import com.mycompany.myshop.testkit.dsl.port.when.steps.WhenBrowseOrderHistory;
import com.mycompany.myshop.testkit.dsl.port.when.steps.WhenCancelOrder;
import com.mycompany.myshop.testkit.dsl.port.when.steps.WhenCarrierReportsDelivery;
import com.mycompany.myshop.testkit.dsl.port.when.steps.WhenDeliverOrder;
import com.mycompany.myshop.testkit.dsl.port.when.steps.WhenShipOrder;
import com.mycompany.myshop.testkit.dsl.port.when.steps.WhenPlaceOrder;
import com.mycompany.myshop.testkit.dsl.port.when.steps.WhenPublishCoupon;
import com.mycompany.myshop.testkit.dsl.port.when.steps.WhenViewOrder;
import com.mycompany.myshop.testkit.dsl.port.when.steps.WhenBrowseCustomers;
import com.mycompany.myshop.testkit.dsl.port.when.steps.WhenUpdateProfile;
import com.mycompany.myshop.testkit.dsl.port.when.steps.WhenViewProfile;
import com.mycompany.myshop.testkit.dsl.port.when.steps.WhenViewProduct;
import com.mycompany.myshop.testkit.dsl.port.when.steps.WhenManageCart;
import com.mycompany.myshop.testkit.dsl.port.when.steps.WhenCheckOut;

public interface WhenStage {
    WhenPlaceOrder placeOrder();

    WhenCancelOrder cancelOrder();

    /** The admin hands the order to the carrier (API only). */
    WhenShipOrder shipOrder();

    /** The carrier delivers the order's shipment and says so when it is next asked. */
    WhenCarrierReportsDelivery carrierReportsDelivery();

    WhenDeliverOrder deliverOrder();

    WhenViewOrder viewOrder();

    WhenPublishCoupon publishCoupon();

    WhenBrowseCoupons browseCoupons();

    WhenBrowseOrderHistory browseOrderHistory();

    WhenBrowseCustomers browseCustomers();

    WhenViewProfile viewProfile();

    WhenUpdateProfile updateProfile();

    WhenBrowseCatalog browseCatalog();

    WhenViewProduct viewProduct();

    WhenManageCart manageCart();

    WhenCheckOut checkOut();
}
