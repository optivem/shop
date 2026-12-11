package com.mycompany.myshop.testkit.dsl.port.then.steps;

import com.mycompany.myshop.testkit.dsl.port.then.steps.base.ThenStep;

/** The catalog the executed browse showed. SKUs are aliases; titles, brands, prices and labels are literals as shown. */
public interface ThenCatalog extends ThenStep<ThenCatalog> {
    /** The page has no serious or critical axe violations (UI channel only). */
    ThenCatalog isAccessible();

    /** Exactly these products, in this order. */
    ThenCatalog showsProducts(String... skuAliases);

    ThenCatalog showsNoProducts();

    /** Each listed product shows its real, loaded photo rather than the placeholder (UI channel only). */
    ThenCatalog showsPhotoOfEveryProduct();

    ThenCatalog hasProductCount(int expectedCount);

    ThenCatalog showsProduct(String skuAlias, String expectedTitle, String expectedBrand, String expectedPrice);

    /** The units in stock the catalog reports for the product (API channel only). */
    ThenCatalog hasAvailableQuantity(String skuAlias, int expectedQuantity);

    /** The category filter's options, "All" included, in order. */
    ThenCatalog offersCategories(String... expectedCategories);

    ThenCatalog hasCategorySelected(String expectedCategory);

    ThenCatalog offersBrands(String... expectedBrands);

    ThenCatalog hasNoBrandTicked();

    ThenCatalog hasSort(String expectedSort);

    ThenCatalog showsMessage(String expectedMessage);

    ThenCatalog offersToClearFilters();

    /** The rest of the site keeps working: the acting user can still open their order history. */
    ThenCatalog canOpenMyOrders();
}
