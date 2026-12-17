package com.mycompany.myshop.testkit.dsl.port.given.steps;

import com.mycompany.myshop.testkit.dsl.port.given.steps.base.GivenStep;

public interface GivenProduct extends GivenStep {
    GivenProduct withSku(String sku);

    GivenProduct withUnitPrice(String unitPrice);

    GivenProduct withTitle(String title);

    GivenProduct withDescription(String description);

    GivenProduct withCategory(String category);

    GivenProduct withBrand(String brand);

    GivenProduct withImageUrl(String imageUrl);

    /** The product's weight in kilograms, as the ERP reports it (such as "1.5"). */
    GivenProduct withWeight(String weight);

    /** The units the ERP reports in stock (stub only: the real ERP's stock is read-only). */
    GivenProduct withAvailableQuantity(int availableQuantity);
}
