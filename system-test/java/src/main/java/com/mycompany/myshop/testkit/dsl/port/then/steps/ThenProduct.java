package com.mycompany.myshop.testkit.dsl.port.then.steps;

import com.mycompany.myshop.testkit.dsl.port.then.steps.base.ThenStep;

public interface ThenProduct extends ThenStep<ThenProduct> {
    ThenProduct hasSku(String sku);

    ThenProduct hasPrice(String price);

    /** The ERP reports an available quantity, and it is not negative. The value itself is the ERP's (not configurable). */
    ThenProduct hasAvailableQuantity();

    ThenProduct hasTitle(String title);

    ThenProduct hasDescription(String description);

    ThenProduct hasCategory(String category);

    ThenProduct hasBrand(String brand);

    ThenProduct hasImageUrl(String imageUrl);

    /** The ERP reports this weight in kilograms for the product (such as "1.5"). */
    ThenProduct hasWeight(String weight);

    /** The product's image URL serves a non-empty image of this content type. */
    ThenProduct hasImageOfType(String contentType);
}
