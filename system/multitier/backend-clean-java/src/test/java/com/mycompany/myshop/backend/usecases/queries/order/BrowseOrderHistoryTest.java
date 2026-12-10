package com.mycompany.myshop.backend.usecases.queries.order;

import com.mycompany.myshop.backend.usecases.CurrentUser;
import com.mycompany.myshop.backend.usecases.queries.common.Page;
import com.mycompany.myshop.backend.usecases.queries.common.PageSpec;
import com.mycompany.myshop.backend.usecases.queries.order.ports.OrderReader;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BrowseOrderHistoryTest {

    @Mock
    private OrderReader orderReader;

    @InjectMocks
    private BrowseOrderHistory browseOrderHistory;

    @Test
    void adminCustomerFilterGoesToTheReader() {
        givenAnEmptyPage();
        var caller = new CurrentUser("admin-user", "admin", true);

        var result = browseOrderHistory.execute(new BrowseOrderHistoryRequest(null, " alice ", null, null, caller));

        assertThat(result.isOk()).isTrue();
        verify(orderReader).listOrders(isNull(), eq("alice"), isNull(), any(PageSpec.class));
    }

    // A customer is already limited to their own orders; the filter must not let them name another.
    @Test
    void customerFilterIsIgnoredForACustomer() {
        givenAnEmptyPage();
        var caller = new CurrentUser("customer-user", "customer", false);

        browseOrderHistory.execute(new BrowseOrderHistoryRequest(null, "alice", null, null, caller));

        verify(orderReader).listOrders(eq("customer-user"), isNull(), isNull(), any(PageSpec.class));
    }

    private void givenAnEmptyPage() {
        when(orderReader.listOrders(any(), any(), any(), any(PageSpec.class)))
                .thenReturn(new Page<>(List.of(), 1, 50, 0));
    }

    // A null owner means "every owner" to the reader, so a customer whose token carries no subject
    // must not reach it: they see no orders rather than everyone's.
    @Test
    void customerWithNoSubjectSeesNoOrders() {
        var caller = new CurrentUser(null, "someone", false);

        var result = browseOrderHistory.execute(new BrowseOrderHistoryRequest(null, null, null, null, caller));

        assertThat(result.isOk()).isTrue();
        assertThat(result.value().orders()).isEmpty();
        assertThat(result.value().totalElements()).isZero();
        verifyNoInteractions(orderReader);
    }
}
