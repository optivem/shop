using System.Net;
using System.Text;
using Microsoft.Extensions.Configuration;
using MyCompany.MyShop.Backend.Core.Exceptions;
using MyCompany.MyShop.Backend.Core.Services.External;
using Xunit;

namespace MyCompany.MyShop.Backend.Tests.Unit;

/// <summary>
/// The payment gateway, with the payment provider scripted at the HTTP boundary: approved and declined are
/// answers, an error status or an unreadable body is "unavailable", and the token is sent on unchanged.
/// </summary>
public class PaymentGatewayTest
{
    private static (PaymentGateway Gateway, ScriptedPaymentHandler Provider) Gateway(HttpStatusCode status, string body)
    {
        var provider = new ScriptedPaymentHandler(status, body);
        var configuration = new ConfigurationBuilder()
            .AddInMemoryCollection(new Dictionary<string, string?> { ["Payment:Url"] = "http://payment.test/payment" })
            .Build();
        return (new PaymentGateway(new HttpClient(provider), configuration), provider);
    }

    [Fact]
    public async Task PayAsync_ApprovedReturnsThePaymentReferenceAndPostsAmountAndToken()
    {
        var (gateway, provider) = Gateway(HttpStatusCode.OK,
            "{\"status\":\"APPROVED\",\"paymentReference\":\"PAY-1\",\"amount\":12.50,\"reason\":null,\"extra\":1}");

        var payment = await gateway.PayAsync(12.50m, "tok_visa");

        Assert.True(payment.IsApproved);
        Assert.Equal("PAY-1", payment.PaymentReference);
        Assert.Equal(HttpMethod.Post, provider.Method);
        Assert.Equal("http://payment.test/payment/api/payments", provider.Uri);
        Assert.Contains("\"amount\":12.50", provider.Body);
        Assert.Contains("\"paymentToken\":\"tok_visa\"", provider.Body);
    }

    [Fact]
    public async Task PayAsync_DeclinedIsAnAnswer()
    {
        var (gateway, _) = Gateway(HttpStatusCode.OK, "{\"status\":\"DECLINED\",\"reason\":\"Card declined\"}");

        var payment = await gateway.PayAsync(5m, "tok_declined");

        Assert.False(payment.IsApproved);
        Assert.Null(payment.PaymentReference);
    }

    [Theory]
    [InlineData(HttpStatusCode.ServiceUnavailable, "{}")]
    [InlineData(HttpStatusCode.BadRequest, "{}")]
    [InlineData(HttpStatusCode.OK, "not json")]
    public async Task PayAsync_NoAnswerIsPaymentUnavailable(HttpStatusCode status, string body)
    {
        var (gateway, _) = Gateway(status, body);

        await Assert.ThrowsAsync<PaymentUnavailableException>(() => gateway.PayAsync(5m, "tok_unavailable"));
    }

    private sealed class ScriptedPaymentHandler(HttpStatusCode status, string body) : HttpMessageHandler
    {
        public HttpMethod? Method { get; private set; }
        public string? Uri { get; private set; }
        public string Body { get; private set; } = string.Empty;

        protected override async Task<HttpResponseMessage> SendAsync(HttpRequestMessage request, CancellationToken cancellationToken)
        {
            Method = request.Method;
            Uri = request.RequestUri!.ToString();
            Body = request.Content == null ? string.Empty : await request.Content.ReadAsStringAsync(cancellationToken);
            return new HttpResponseMessage(status) { Content = new StringContent(body, Encoding.UTF8, "application/json") };
        }
    }
}
