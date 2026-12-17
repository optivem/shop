package com.mycompany.myshop.testkit.dsl.core.scenario.then.steps;

import com.mycompany.myshop.testkit.driver.port.external.erp.dtos.GetProductResponse;
import com.mycompany.myshop.testkit.dsl.core.usecase.UseCaseDsl;
import com.mycompany.myshop.testkit.dsl.core.usecase.external.erp.usecases.GetProductVerification;
import com.mycompany.myshop.testkit.dsl.core.scenario.ExecutionResultContext;
import com.mycompany.myshop.testkit.dsl.core.shared.VoidVerification;
import com.mycompany.myshop.testkit.dsl.port.then.steps.ThenProduct;

public class ThenProductImpl extends BaseThenStep<Void, VoidVerification> implements ThenProduct {
    private final GetProductResponse product;
    private final GetProductVerification verification;

    public ThenProductImpl(UseCaseDsl app, ExecutionResultContext executionResult, GetProductResponse product,
                           GetProductVerification verification) {
        super(app, executionResult, null);
        this.product = product;
        this.verification = verification;
    }

    @Override
    public ThenProductImpl hasSku(String sku) {
        verification.sku(sku);
        return this;
    }

    @Override
    public ThenProductImpl hasPrice(String price) {
        verification.price(price);
        return this;
    }

    @Override
    public ThenProductImpl hasAvailableQuantity() {
        verification.hasAvailableQuantity();
        return this;
    }

    @Override
    public ThenProductImpl hasTitle(String title) {
        verification.title(title);
        return this;
    }

    @Override
    public ThenProductImpl hasDescription(String description) {
        verification.description(description);
        return this;
    }

    @Override
    public ThenProductImpl hasCategory(String category) {
        verification.category(category);
        return this;
    }

    @Override
    public ThenProductImpl hasBrand(String brand) {
        verification.brand(brand);
        return this;
    }

    @Override
    public ThenProductImpl hasImageUrl(String imageUrl) {
        verification.imageUrl(imageUrl);
        return this;
    }

    @Override
    public ThenProductImpl hasImageOfType(String contentType) {
        verification.hasImageUrl();
        app.erp().getProductImage()
                .imageUrl(product.getImageUrl())
                .execute()
                .shouldSucceed()
                .contentType(contentType)
                .notEmpty();
        return this;
    }

    @Override
    public ThenProductImpl and() {
        return this;
    }

    @Override
    public ThenProductImpl hasWeight(String weight) {
        verification.weight(weight);
        return this;
    }
}
