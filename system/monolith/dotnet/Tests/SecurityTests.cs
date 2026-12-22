using System.Net;
using System.Net.Http.Headers;
using Xunit;

namespace MyCompany.MyShop.Monolith.Tests;

public class SecurityTests : IClassFixture<ShopWebApplicationFactory>
{
    private readonly ShopWebApplicationFactory _factory;

    public SecurityTests(ShopWebApplicationFactory factory) => _factory = factory;

    private HttpClient Client(string? token = null)
    {
        var client = _factory.CreateClient(new() { AllowAutoRedirect = false });
        if (token != null)
            client.DefaultRequestHeaders.Authorization = new AuthenticationHeaderValue("Bearer", token);
        return client;
    }

    [Fact]
    public async Task Health_IsPublic()
    {
        var response = await Client().GetAsync("/health");
        Assert.Equal(HttpStatusCode.OK, response.StatusCode);
    }

    [Fact]
    public async Task Responses_CarryTheSecurityHeaders()
    {
        var response = await Client().GetAsync("/health");
        AssertSecurityHeaders(response);
    }

    [Fact]
    public async Task ErrorResponses_CarryTheSecurityHeaders()
    {
        var response = await Client().GetAsync("/api/orders");
        Assert.Equal(HttpStatusCode.Unauthorized, response.StatusCode);
        AssertSecurityHeaders(response);
    }

    private static void AssertSecurityHeaders(HttpResponseMessage response)
    {
        Assert.Equal(Api.Security.SecurityHeaders.ContentSecurityPolicy,
            response.Headers.GetValues("Content-Security-Policy").Single());
        Assert.Equal(Api.Security.SecurityHeaders.PermissionsPolicy, response.Headers.GetValues("Permissions-Policy").Single());
        Assert.Equal("same-origin", response.Headers.GetValues("Cross-Origin-Opener-Policy").Single());
        Assert.Equal("strict-origin-when-cross-origin", response.Headers.GetValues("Referrer-Policy").Single());
        Assert.Equal("max-age=31536000", response.Headers.GetValues("Strict-Transport-Security").Single());
        Assert.Equal("nosniff", response.Headers.GetValues("X-Content-Type-Options").Single());
        Assert.Equal("DENY", response.Headers.GetValues("X-Frame-Options").Single());
        Assert.False(response.Headers.Contains("Server"));
    }

    [Fact]
    public async Task Liveness_IsPublic_AndShowsOnlyTheStatus()
    {
        var response = await Client().GetAsync("/livez");
        Assert.Equal(HttpStatusCode.OK, response.StatusCode);
        Assert.Equal("{\"status\":\"UP\"}", await response.Content.ReadAsStringAsync());
    }

    [Theory]
    [InlineData("/api/orders")]
    [InlineData("/api/orders/ORD-1/tracking")]
    [InlineData("/api/coupons")]
    [InlineData("/api/admin/customers")]
    public async Task Api_WithoutToken_Returns401(string path)
    {
        var response = await Client().GetAsync(path);
        Assert.Equal(HttpStatusCode.Unauthorized, response.StatusCode);
        Assert.Equal("application/problem+json", response.Content.Headers.ContentType?.MediaType);
    }

    [Theory]
    [InlineData("/new-order")]
    [InlineData("/order-history")]
    [InlineData("/admin-coupons")]
    [InlineData("/account")]
    [InlineData("/checkout")]
    [InlineData("/sign-in?returnUrl=%2Fcart")]
    [InlineData("/sign-up?returnUrl=%2Fcart")]
    public async Task Page_WithoutSession_RedirectsToKeycloak(string path)
    {
        var response = await Client().GetAsync(path);
        Assert.Equal(HttpStatusCode.Redirect, response.StatusCode);
        var location = response.Headers.Location!.ToString();
        Assert.StartsWith(ShopWebApplicationFactory.Issuer + "/protocol/openid-connect/auth", location);
        Assert.Contains("code_challenge_method=S256", location);
    }

    [Theory]
    [InlineData("/sign-up?returnUrl=%2Fcart", true)]
    [InlineData("/sign-in?returnUrl=%2Fcart", false)]
    public async Task SignUp_AsksKeycloakForItsRegistrationForm(string path, bool registration)
    {
        var location = (await Client().GetAsync(path)).Headers.Location!.ToString();
        Assert.Equal(registration, location.Contains("prompt=create"));
    }

    [Fact]
    public async Task Orders_WithCustomerToken_Returns200()
    {
        var response = await Client(_factory.CreateToken("CUSTOMER")).GetAsync("/api/orders");
        Assert.Equal(HttpStatusCode.OK, response.StatusCode);
    }

    [Fact]
    public async Task PlaceOrder_WithAdminToken_Returns403()
    {
        var response = await Client(_factory.CreateToken("ADMIN"))
            .PostAsync("/api/orders", new StringContent("{}", System.Text.Encoding.UTF8, "application/json"));
        Assert.Equal(HttpStatusCode.Forbidden, response.StatusCode);
    }

    [Fact]
    public async Task Coupons_WithCustomerToken_Returns403()
    {
        var response = await Client(_factory.CreateToken("CUSTOMER")).GetAsync("/api/coupons");
        Assert.Equal(HttpStatusCode.Forbidden, response.StatusCode);
    }

    [Fact]
    public async Task Coupons_WithAdminToken_Returns200()
    {
        var response = await Client(_factory.CreateToken("ADMIN")).GetAsync("/api/coupons");
        Assert.Equal(HttpStatusCode.OK, response.StatusCode);
    }

    [Fact]
    public async Task Customers_WithCustomerToken_Returns403()
    {
        var response = await Client(_factory.CreateToken("CUSTOMER")).GetAsync("/api/admin/customers");
        Assert.Equal(HttpStatusCode.Forbidden, response.StatusCode);
        Assert.Equal("application/problem+json", response.Content.Headers.ContentType?.MediaType);
    }

    [Fact]
    public async Task Customers_WithAdminToken_Returns200()
    {
        var response = await Client(_factory.CreateToken("ADMIN")).GetAsync("/api/admin/customers");
        Assert.Equal(HttpStatusCode.OK, response.StatusCode);
        Assert.StartsWith("[", await response.Content.ReadAsStringAsync());
    }

    [Fact]
    public async Task Ship_WithCustomerToken_Returns403()
    {
        var response = await Client(_factory.CreateToken("CUSTOMER")).PostAsync("/api/orders/ORD-1/ship", null);
        Assert.Equal(HttpStatusCode.Forbidden, response.StatusCode);
    }

    [Fact]
    public async Task Ship_WithAdminToken_ReachesTheOrder()
    {
        var response = await Client(_factory.CreateToken("ADMIN")).PostAsync("/api/orders/ORD-MISSING/ship", null);
        Assert.Equal(HttpStatusCode.NotFound, response.StatusCode);
    }

    [Fact]
    public async Task Deliver_WithCustomerToken_Returns403()
    {
        var response = await Client(_factory.CreateToken("CUSTOMER")).PostAsync("/api/orders/ORD-1/deliver", null);
        Assert.Equal(HttpStatusCode.Forbidden, response.StatusCode);
    }

    [Fact]
    public async Task WrongAudience_Returns401()
    {
        var token = _factory.CreateToken("ADMIN", audience: "someone-else");
        var response = await Client(token).GetAsync("/api/orders");
        Assert.Equal(HttpStatusCode.Unauthorized, response.StatusCode);
    }

    [Fact]
    public async Task ExpiredToken_Returns401()
    {
        var token = _factory.CreateToken("ADMIN", lifetime: TimeSpan.FromMinutes(-5));
        var response = await Client(token).GetAsync("/api/orders");
        Assert.Equal(HttpStatusCode.Unauthorized, response.StatusCode);
    }
}
