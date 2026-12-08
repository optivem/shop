package com.mycompany.myshop.testkit.dsl.core.usecase.usecases;

import com.mycompany.myshop.testkit.driver.port.MyShopDriver;
import com.mycompany.myshop.testkit.driver.port.dtos.SignUpRequest;
import com.mycompany.myshop.testkit.dsl.core.shared.UseCaseContext;
import com.mycompany.myshop.testkit.dsl.core.shared.UseCaseResult;
import com.mycompany.myshop.testkit.dsl.core.shared.VoidVerification;
import com.mycompany.myshop.testkit.dsl.core.usecase.usecases.base.BaseMyShopUseCase;

/** A visitor registers as a customer (UC-013) with this account and shipping country (UI only). */
public class RegisterCustomer extends BaseMyShopUseCase<Void, VoidVerification> {
    private final SignUpRequest.SignUpRequestBuilder request = SignUpRequest.builder();

    public RegisterCustomer(MyShopDriver driver, UseCaseContext context) {
        super(driver, context);
    }

    public RegisterCustomer account(String username, String password) {
        request.username(username).password(password);
        return this;
    }

    public RegisterCustomer email(String email) {
        request.email(email);
        return this;
    }

    public RegisterCustomer name(String firstName, String lastName) {
        request.firstName(firstName).lastName(lastName);
        return this;
    }

    public RegisterCustomer country(String country) {
        request.country(country);
        return this;
    }

    @Override
    public UseCaseResult<Void, VoidVerification> execute() {
        var result = driver.signUp(request.build()).mapVoid();
        return new UseCaseResult<>(result, context, VoidVerification::new);
    }
}
