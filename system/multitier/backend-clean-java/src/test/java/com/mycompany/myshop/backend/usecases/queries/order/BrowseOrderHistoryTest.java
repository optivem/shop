package com.mycompany.myshop.backend.usecases.queries.order;

import com.mycompany.myshop.backend.usecases.CurrentUser;
import com.mycompany.myshop.backend.usecases.queries.order.ports.OrderReader;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;

@ExtendWith(MockitoExtension.class)
class BrowseOrderHistoryTest {

    @Mock
    private OrderReader orderReader;

    @InjectMocks
    private BrowseOrderHistory browseOrderHistory;

    // A null owner means "every owner" to the reader, so a customer whose token carries no subject
    // must not reach it: they see no orders rather than everyone's.
    @Test
    void customerWithNoSubjectSeesNoOrders() {
        var caller = new CurrentUser(null, "someone", false);

        var result = browseOrderHistory.execute(new BrowseOrderHistoryRequest(null, null, null, caller));

        assertThat(result.isOk()).isTrue();
        assertThat(result.value().orders()).isEmpty();
        assertThat(result.value().totalElements()).isZero();
        verifyNoInteractions(orderReader);
    }
}
