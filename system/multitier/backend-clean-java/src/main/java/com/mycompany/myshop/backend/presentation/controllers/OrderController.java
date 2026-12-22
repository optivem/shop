package com.mycompany.myshop.backend.presentation.controllers;

import com.mycompany.myshop.backend.presentation.UseCaseResponder;
import com.mycompany.myshop.backend.usecases.UseCase;
import com.mycompany.myshop.backend.usecases.queries.order.BrowseOrderHistoryRequest;
import com.mycompany.myshop.backend.usecases.commands.order.CancelOrderRequest;
import com.mycompany.myshop.backend.usecases.commands.order.DeliverOrderRequest;
import com.mycompany.myshop.backend.usecases.commands.order.PlaceOrderRequest;
import com.mycompany.myshop.backend.usecases.commands.order.PollDeliveryRequest;
import com.mycompany.myshop.backend.usecases.commands.order.ShipOrderRequest;
import com.mycompany.myshop.backend.usecases.commands.order.TrackOrderRequest;
import com.mycompany.myshop.backend.usecases.commands.order.TrackOrderResponse;
import com.mycompany.myshop.backend.usecases.queries.order.ViewOrderDetailsRequest;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import com.mycompany.myshop.backend.usecases.queries.order.ViewOrderDetailsResponse;
import com.mycompany.myshop.backend.usecases.commands.order.PlaceOrderResponse;
import com.mycompany.myshop.backend.usecases.queries.order.BrowseOrderHistoryResponse;

@RestController
public class OrderController {

    private final UseCase<BrowseOrderHistoryRequest, BrowseOrderHistoryResponse> browseOrderHistory;
    private final UseCase<PlaceOrderRequest, PlaceOrderResponse> placeOrder;
    private final UseCase<PollDeliveryRequest, Void> pollDelivery;
    private final UseCase<ViewOrderDetailsRequest, ViewOrderDetailsResponse> viewOrderDetails;
    private final UseCase<TrackOrderRequest, TrackOrderResponse> trackOrder;
    private final UseCase<CancelOrderRequest, Void> cancelOrder;
    private final UseCase<ShipOrderRequest, Void> shipOrder;
    private final UseCase<DeliverOrderRequest, Void> deliverOrder;
    private final UseCaseResponder responder;

    // one arg per use case -- the controller names each one it answers for
    @SuppressWarnings("java:S107")
    public OrderController(UseCase<BrowseOrderHistoryRequest, BrowseOrderHistoryResponse> browseOrderHistory, UseCase<PlaceOrderRequest, PlaceOrderResponse> placeOrder,
                           UseCase<PollDeliveryRequest, Void> pollDelivery,
                           UseCase<ViewOrderDetailsRequest, ViewOrderDetailsResponse> viewOrderDetails,
                           UseCase<TrackOrderRequest, TrackOrderResponse> trackOrder, UseCase<CancelOrderRequest, Void> cancelOrder,
                           UseCase<ShipOrderRequest, Void> shipOrder, UseCase<DeliverOrderRequest, Void> deliverOrder,
                           UseCaseResponder responder) {
        this.browseOrderHistory = browseOrderHistory;
        this.placeOrder = placeOrder;
        this.pollDelivery = pollDelivery;
        this.viewOrderDetails = viewOrderDetails;
        this.trackOrder = trackOrder;
        this.cancelOrder = cancelOrder;
        this.shipOrder = shipOrder;
        this.deliverOrder = deliverOrder;
        this.responder = responder;
    }

    @GetMapping("/api/orders")
    public ResponseEntity<Object> browseOrderHistory(@RequestParam(required = false) String orderNumber,
                                                     @RequestParam(required = false) String customer,
                                                     @RequestParam(required = false) Integer page,
                                                     @RequestParam(required = false) Integer size,
                                                     Authentication authentication,
                                                     @AuthenticationPrincipal Jwt jwt) {
        var result = browseOrderHistory.execute(new BrowseOrderHistoryRequest(
                orderNumber, customer, page, size, CurrentUserResolver.resolve(authentication, jwt)));
        return responder.respond(result, response ->
                ResponseEntity.ok(response));
    }

    @PostMapping("/api/orders")
    public ResponseEntity<Object> placeOrder(@Valid @RequestBody PlaceOrderRequest request,
                                             Authentication authentication,
                                             @AuthenticationPrincipal Jwt jwt) {
        request.setCaller(CurrentUserResolver.resolve(authentication, jwt));
        var result = placeOrder.execute(request);
        return responder.respond(result, response -> ResponseEntity
                .created(URI.create("/api/orders/" + response.orderNumber()))
                .body(response));
    }

    @GetMapping("/api/orders/{orderNumber}")
    public ResponseEntity<Object> getOrder(@PathVariable String orderNumber,
                                           Authentication authentication,
                                           @AuthenticationPrincipal Jwt jwt) {
        var caller = CurrentUserResolver.resolve(authentication, jwt);
        // First, so the view reads a delivery the carrier has just reported. It refuses nothing; whether the
        // order exists for this caller is the view's answer.
        pollDelivery.execute(new PollDeliveryRequest(orderNumber, caller));
        var result = viewOrderDetails.execute(new ViewOrderDetailsRequest(orderNumber, caller));
        return responder.respond(result, ResponseEntity::ok);
    }

    @GetMapping("/api/orders/{orderNumber}/tracking")
    public ResponseEntity<Object> trackOrder(@PathVariable String orderNumber,
                                             Authentication authentication,
                                             @AuthenticationPrincipal Jwt jwt) {
        var result = trackOrder.execute(new TrackOrderRequest(
                orderNumber, CurrentUserResolver.resolve(authentication, jwt)));
        return responder.respond(result, ResponseEntity::ok);
    }

    @PostMapping("/api/orders/{orderNumber}/cancel")
    public ResponseEntity<Object> cancelOrder(@PathVariable String orderNumber,
                                              Authentication authentication,
                                              @AuthenticationPrincipal Jwt jwt) {
        var result = cancelOrder.execute(new CancelOrderRequest(
                orderNumber, CurrentUserResolver.resolve(authentication, jwt)));
        return responder.respond(result, ignored -> ResponseEntity.noContent().build());
    }

    @PostMapping("/api/orders/{orderNumber}/ship")
    public ResponseEntity<Object> shipOrder(@PathVariable String orderNumber) {
        var result = shipOrder.execute(new ShipOrderRequest(orderNumber));
        return responder.respond(result, ignored -> ResponseEntity.noContent().build());
    }

    @PostMapping("/api/orders/{orderNumber}/deliver")
    public ResponseEntity<Object> deliverOrder(@PathVariable String orderNumber) {
        var result = deliverOrder.execute(new DeliverOrderRequest(orderNumber));
        return responder.respond(result, ignored -> ResponseEntity.noContent().build());
    }
}
