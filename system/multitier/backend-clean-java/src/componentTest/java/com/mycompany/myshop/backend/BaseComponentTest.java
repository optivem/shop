package com.mycompany.myshop.backend;

import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;

import tools.jackson.databind.ObjectMapper;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.mycompany.myshop.backend.backendtest.configuration.TestAuthConfiguration;
import com.mycompany.myshop.backend.backendtest.configuration.TestTokens;
import com.mycompany.myshop.backend.backendtest.configuration.TestcontainersConfiguration;
import com.mycompany.myshop.backend.infrastructure.persistence.repositories.CouponJpaRepository;
import com.mycompany.myshop.backend.infrastructure.persistence.repositories.OrderJpaRepository;
import com.mycompany.myshop.backend.domain.gateways.ClockGateway;
import com.mycompany.myshop.backend.domain.gateways.ErpGateway;
import com.mycompany.myshop.backend.domain.gateways.TaxGateway;
import com.mycompany.myshop.backend.testkit.driver.adapter.api.BackendDriver;
import com.mycompany.myshop.backend.backendtest.configuration.ExternalSystemMode;
import com.mycompany.myshop.backend.backendtest.configuration.StubDrivers;
import com.mycompany.myshop.backend.testkit.driver.adapter.sut.SutClockReader;
import com.mycompany.myshop.backend.testkit.driver.adapter.sut.SutErpReader;
import com.mycompany.myshop.backend.testkit.driver.adapter.sut.SutTaxReader;
import com.mycompany.myshop.backend.testkit.dsl.core.ScenarioDslImpl;
import com.mycompany.myshop.backend.testkit.dsl.core.usecase.UseCaseDsl;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.http.HttpMethod;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatusCode;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.client.RestClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@Import({TestcontainersConfiguration.class, TestAuthConfiguration.class})
public abstract class BaseComponentTest {

    protected static final WireMockServer ERP = new WireMockServer(options().dynamicPort());
    protected static final WireMockServer TAX = new WireMockServer(options().dynamicPort());
    protected static final WireMockServer CLOCK = new WireMockServer(options().dynamicPort());
    protected static final WireMockServer PAYMENT = new WireMockServer(options().dynamicPort());

    static {
        ERP.start();
        TAX.start();
        CLOCK.start();
        PAYMENT.start();
    }

    @DynamicPropertySource
    static void externalSystemProperties(DynamicPropertyRegistry registry) {
        // Drive the ClockGateway through HTTP (rather than Instant.now()) so time is controllable.
        registry.add("external.system-mode", ExternalSystemMode.STUB::propertyValue);
        registry.add("erp.url", ERP::baseUrl);
        registry.add("tax.url", TAX::baseUrl);
        registry.add("clock.url", CLOCK::baseUrl);
        registry.add("payment.url", PAYMENT::baseUrl);
    }

    @LocalServerPort
    protected int port;

    /**
     * The application's own {@link RestClient} builder (Boot's message converters). Error statuses
     * are not turned into exceptions: the tests assert the 4xx/5xx response itself.
     */
    @Autowired
    private RestClient.Builder restClientBuilder;

    /** The client the driver talks to the app through; interceptors (if any) are added in {@link #setUp}. */
    protected RestClient restClient;

    /** A client with no default headers, for tests that choose their own token (or send none). */
    protected RestClient rawClient() {
        return newClientBuilder().build();
    }

    private RestClient.Builder newClientBuilder() {
        return restClientBuilder.clone()
            .baseUrl("http://localhost:" + port)
            .defaultStatusHandler(HttpStatusCode::isError, (request, response) -> { });
    }

    @Autowired
    protected ObjectMapper objectMapper;

    @Autowired
    protected OrderJpaRepository orderRepository;

    @Autowired
    protected CouponJpaRepository couponRepository;

    @Autowired
    protected ErpGateway erpGateway;

    @Autowired
    protected TaxGateway taxGateway;

    @Autowired
    protected ClockGateway clockGateway;

    protected UseCaseDsl app;

    protected ScenarioDslImpl scenario;

    @BeforeEach
    void resetComponentState() {
        ERP.resetAll();
        TAX.resetAll();
        CLOCK.resetAll();
        PAYMENT.resetAll();
        // Every placed order takes a payment: approved unless a test stubs another answer (priority 5 wins).
        PAYMENT.stubFor(post(urlEqualTo("/api/payments")).atPriority(10)
                .willReturn(okJson("{\"status\":\"APPROVED\",\"paymentReference\":\"PAY-000001\",\"amount\":null,\"reason\":null}")));
        orderRepository.deleteAll();
        couponRepository.deleteAll();

        // Calls through the shared client are made as an admin, except placing an order, which only a
        // customer may do; the security tests use their own client.
        restClient = newClientBuilder()
            .requestInterceptor((request, body, execution) -> {
                var placesOrder = request.getMethod() == HttpMethod.POST && "/api/orders".equals(request.getURI().getPath());
                request.getHeaders().setBearerAuth(placesOrder ? TestTokens.CUSTOMER_TOKEN : TestTokens.ADMIN_TOKEN);
                return execution.execute(request, body);
            })
            .build();

        // Wired here rather than as field initializers: restClient/objectMapper are autowired
        // instance fields, not yet populated at field-init time.
        app = new UseCaseDsl(
            new BackendDriver(restClient),
            objectMapper,
            StubDrivers.erp(ERP),
            StubDrivers.tax(TAX),
            StubDrivers.clock(CLOCK),
            new SutErpReader(erpGateway),
            new SutTaxReader(taxGateway),
            new SutClockReader(clockGateway));
        scenario = new ScenarioDslImpl(app);
    }
}
