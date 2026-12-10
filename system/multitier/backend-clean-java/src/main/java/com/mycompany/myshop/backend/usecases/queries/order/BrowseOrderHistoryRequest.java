package com.mycompany.myshop.backend.usecases.queries.order;

import com.mycompany.myshop.backend.usecases.CurrentUser;

// A null size means "use the default"; anything else must be 1..MAX_SIZE. A null page
// means the first one, which is page 1 rather than page 0 -- see PageSpec for why. The caller decides
// whose orders are listed: a customer's own, or everyone's for an admin. customerFilter is an admin's
// choice of one customer (their exact name); a customer's is ignored.
public record BrowseOrderHistoryRequest(String orderNumberFilter, String customerFilter, Integer page, Integer size,
                                        CurrentUser caller) { }
