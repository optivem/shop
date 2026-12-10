package com.mycompany.myshop.backend.usecases.queries.order;

import com.mycompany.myshop.backend.common.Result;
import com.mycompany.myshop.backend.usecases.UseCase;
import com.mycompany.myshop.backend.usecases.UseCaseError;
import com.mycompany.myshop.backend.usecases.queries.common.PageSpec;
import com.mycompany.myshop.backend.usecases.queries.order.ports.OrderReader;

import java.util.List;

// A pure query. The optional order-number filter and the page both go to the port instead of
// branching here, so the LIKE and the OFFSET stay in SQL and this use case has
// nothing left to decide but which pages it is willing to ask for.
//
// Those bounds are the use case's to enforce and nobody else's: the adapter would honour any
// numbers it is handed, and the controller is the layer that has just been told two numbers by a
// stranger. A page below the first is rejected; a page past the last is not, because "page 900 of
// 26" is an empty list rather than a mistake, and a client walking off the end should see the end.
public class BrowseOrderHistory implements UseCase<BrowseOrderHistoryRequest, BrowseOrderHistoryResponse> {

    private static final String FIELD_PAGE = "page";
    private static final String FIELD_SIZE = "size";

    private final OrderReader orderReader;

    public BrowseOrderHistory(OrderReader orderReader) {
        this.orderReader = orderReader;
    }

    @Override
    public Result<BrowseOrderHistoryResponse, UseCaseError> execute(BrowseOrderHistoryRequest request) {
        if (!PageSpec.isValidPage(request.page())) {
            return Result.err(new UseCaseError.Invalid(FIELD_PAGE,
                    "Page must be " + PageSpec.FIRST_PAGE + " or greater"));
        }
        if (!PageSpec.isValidSize(request.size())) {
            return Result.err(new UseCaseError.Invalid(FIELD_SIZE,
                    "Page size must be between 1 and " + PageSpec.MAX_SIZE));
        }

        // A customer sees only the orders they placed; an admin sees every order, owned or not.
        // A customer with no subject sees nothing: the reader takes a null owner as "every owner".
        var caller = request.caller();
        var pageSpec = new PageSpec(PageSpec.pageOrFirst(request.page()), PageSpec.sizeOrDefault(request.size()));
        if (!caller.canSeeOwnedOrders()) {
            return Result.ok(new BrowseOrderHistoryResponse(List.of(), pageSpec.page(), pageSpec.size(), 0, 0));
        }

        // The customer filter is an admin's alone: a customer is already limited to their own orders,
        // and must not be able to name someone else's.
        var customer = caller.admin() ? trimToNull(request.customerFilter()) : null;

        var page = orderReader.listOrders(
                caller.ownerScope(),
                customer,
                request.orderNumberFilter(),
                pageSpec);

        return Result.ok(new BrowseOrderHistoryResponse(
                page.items(), page.page(), page.size(), page.totalElements(), page.totalPages()));
    }

    private static String trimToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
