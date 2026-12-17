package com.mycompany.myshop.systemtest.latest.contract.erp;

import com.mycompany.myshop.systemtest.latest.contract.base.BaseExternalSystemContractTest;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

public abstract class BaseErpContractTest extends BaseExternalSystemContractTest {
    @Test
    void shouldBeAbleToGetProduct() {
        assertDoesNotThrow(() -> scenario
                .given().product().withSku("BOOK-123").withUnitPrice("12.00")
                .then().product("BOOK-123").hasSku("BOOK-123").hasPrice("12.00").hasAvailableQuantity());
    }

    @Test
    void shouldBeAbleToGetProductDetails() {
        assertDoesNotThrow(() -> scenario
                .given().product()
                    .withSku("BOOK-123")
                    .withUnitPrice("12.00")
                    .withTitle("Clean Code")
                    .withDescription("A handbook of agile software craftsmanship")
                    .withCategory("Books")
                    .withBrand("Prentice Hall")
                .then().product("BOOK-123")
                    .hasTitle("Clean Code")
                    .hasDescription("A handbook of agile software craftsmanship")
                    .hasCategory("Books")
                    .hasBrand("Prentice Hall"));
    }

    @Test
    void shouldBeAbleToGetProductImageUrl() {
        assertDoesNotThrow(() -> scenario
                .given().product().withSku("BOOK-123").withImageUrl("/erp/images/HP-15.jpg")
                .then().product("BOOK-123").hasImageUrl("/erp/images/HP-15.jpg"));
    }

    @Test
    void shouldBeAbleToGetProductImage() {
        assertDoesNotThrow(() -> scenario
                .given().product().withSku("BOOK-123").withImageUrl("/erp/images/HP-15.jpg")
                .then().product("BOOK-123").hasImageOfType("image/jpeg"));
    }

    @Test
    void shouldBeAbleToGetProductWeight() {
        assertDoesNotThrow(() -> scenario
                .given().product().withSku("SKU-123").withUnitPrice("12.00").withWeight("1.5")
                .then().product("SKU-123").hasPrice("12.00").hasWeight("1.5"));
    }

    @Test
    void shouldBeAbleToListProducts() {
        assertDoesNotThrow(() -> scenario
                .given().products()
                    .withProduct("BOOK-123", "12.00")
                    .withProduct("BOOK-456", "15.50")
                .then().products()
                    .containsProduct("BOOK-123", "12.00")
                    .containsProduct("BOOK-456", "15.50"));
    }
}
