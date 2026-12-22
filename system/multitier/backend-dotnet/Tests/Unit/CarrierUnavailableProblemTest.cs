using System.Text.Json;
using Microsoft.AspNetCore.Http;
using Microsoft.Extensions.Configuration;
using Microsoft.Extensions.Logging.Abstractions;
using MyCompany.MyShop.Backend.Api.Exception;
using MyCompany.MyShop.Backend.Core.Exceptions;
using Xunit;

namespace MyCompany.MyShop.Backend.Tests.Unit;

/// <summary>
/// An unavailable carrier answers 503 problem+json that says what is unavailable, with a Retry-After of the carrier
/// breaker's break duration and none of the carrier's own details.
/// </summary>
public class CarrierUnavailableProblemTest
{
    [Theory]
    [InlineData(CarrierOperation.Shipping, "Shipping is temporarily unavailable")]
    [InlineData(CarrierOperation.Tracking, "Tracking is temporarily unavailable")]
    public async Task CarrierUnavailableIsA503WithRetryAfterAndAGenericDetail(CarrierOperation operation, string detail)
    {
        var configuration = new ConfigurationBuilder()
            .AddInMemoryCollection(new Dictionary<string, string?> { ["Resilience:Carrier:BreakDurationMilliseconds"] = "2500" })
            .Build();
        var handler = new GlobalExceptionHandler(NullLogger<GlobalExceptionHandler>.Instance, configuration);
        var context = new DefaultHttpContext();
        context.Response.Body = new MemoryStream();

        var handled = await handler.TryHandleAsync(context,
            new CarrierUnavailableException(operation, "Carrier API returned status 503. URL: http://carrier.test"), CancellationToken.None);

        Assert.True(handled);
        Assert.Equal(StatusCodes.Status503ServiceUnavailable, context.Response.StatusCode);
        Assert.Equal("3", context.Response.Headers.RetryAfter.ToString());
        Assert.StartsWith("application/problem+json", context.Response.ContentType);
        context.Response.Body.Position = 0;
        using var body = await JsonDocument.ParseAsync(context.Response.Body);
        Assert.Equal(detail, body.RootElement.GetProperty("detail").GetString());
        Assert.Equal(503, body.RootElement.GetProperty("status").GetInt32());
    }
}
