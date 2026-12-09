package com.mycompany.myshop.backend.usecases.queries.order;

import com.mycompany.myshop.backend.usecases.CurrentUser;

// A null size means "use the default"; anything else must be 1..MAX_SIZE. A null page
// means the first one, which is page 1 rather than page 0 -- see PageSpec for why. The caller decides
// whose orders are listed: a customer's own, or everyone's for an admin.
public record BrowseOrderHistoryRequest(String orderNumberFilter, Integer page, Integer size, CurrentUser caller) { }
