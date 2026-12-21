package com.mycompany.myshop.backend.domain.values;

import com.mycompany.myshop.backend.domain.exceptions.ValidationException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

class ProductTest {

    @Test
    void carriesItsSkuAndPrice() {
        var product = new Product(Sku.of("BOOK-123"), Money.of("10.00"));

        assertThat(product.sku()).isEqualTo(Sku.of("BOOK-123"));
        assertThat(product.price()).isEqualTo(Money.of("10.00"));
    }

    @Test
    void rejectsConstructionWithoutASku() {
        var thrown = catchThrowable(() -> new Product(null, Money.of("10.00")));

        assertThat(thrown).isInstanceOf(IllegalArgumentException.class)
                .hasMessage("sku cannot be null");
    }

    @Test
    void rejectsConstructionWithoutAPrice() {
        var thrown = catchThrowable(() -> new Product(Sku.of("BOOK-123"), null));

        assertThat(thrown).isInstanceOf(IllegalArgumentException.class)
                .hasMessage("price cannot be null");
    }

    @Test
    void acceptsAQuantityUpToTheStock() {
        var product = new Product(Sku.of("BOOK-123"), Money.of("10.00"), 2);

        assertThat(catchThrowable(() -> product.requireAvailable(2))).isNull();
    }

    @Test
    void rejectsAQuantityAboveTheStockNamingTheUnitsInStock() {
        var product = new Product(Sku.of("BOOK-123"), Money.of("10.00"), 2);

        var thrown = catchThrowable(() -> product.requireAvailable(3));

        assertThat(thrown).isInstanceOf(ValidationException.class).hasMessage("Only 2 units are in stock");
        assertThat(((ValidationException) thrown).getFieldName()).isEqualTo(OrderPricing.QUANTITY_FIELD_NAME);
    }

    @Test
    void usesTheSingularWhenOneUnitIsInStock() {
        var product = new Product(Sku.of("BOOK-123"), Money.of("10.00"), 1);

        assertThat(catchThrowable(() -> product.requireAvailable(2))).hasMessage("Only 1 unit is in stock");
    }

    @Test
    void rejectsAnyQuantityWhenTheStockIsNegative() {
        var product = new Product(Sku.of("BOOK-123"), Money.of("10.00"), -4);

        assertThat(catchThrowable(() -> product.requireAvailable(1))).hasMessage("Only 0 units are in stock");
    }

    @Test
    void rejectsNothingWhenTheStockIsUnknown() {
        var product = new Product(Sku.of("BOOK-123"), Money.of("10.00"));

        assertThat(catchThrowable(() -> product.requireAvailable(1000))).isNull();
    }
}
