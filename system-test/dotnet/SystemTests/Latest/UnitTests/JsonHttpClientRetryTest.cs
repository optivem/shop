using System.Net;
using System.Text;
using Driver.Adapter.Shared.Client.Http;
using Shouldly;

namespace SystemTests.Latest.UnitTests;

[Trait("Category", "unit")]
public class JsonHttpClientRetryTest
{
    private const string BaseUrl = "http://localhost";
    private const string PlatformPage = "<html><body>502. That's an error. Please try again in 30 seconds.</body></html>";
    private const string AppProblem = "{\"status\":502,\"detail\":\"Upstream failed\"}";

    public class TestError
    {
        public string? Detail { get; set; }
        public int? Status { get; set; }
    }

    public class TestOrder
    {
        public string? Id { get; set; }
    }

    private sealed record Reply(HttpStatusCode Status, string ContentType, string Body);

    private sealed class ScriptedHandler(params Reply[] replies) : HttpMessageHandler
    {
        public int Hits { get; private set; }

        protected override Task<HttpResponseMessage> SendAsync(HttpRequestMessage request, CancellationToken cancellationToken)
        {
            var reply = replies[Math.Min(Hits, replies.Length - 1)];
            Hits++;
            var response = new HttpResponseMessage(reply.Status)
            {
                RequestMessage = request,
                Content = new StringContent(reply.Body, Encoding.UTF8, reply.ContentType)
            };
            response.Headers.Add("Retry-After", "0");
            return Task.FromResult(response);
        }
    }

    private static JsonHttpClient<TestError> CreateClient(HttpMessageHandler handler)
        => new(new HttpClient(handler) { BaseAddress = new Uri(BaseUrl) }, BaseUrl);

    [Fact]
    public async Task PlatformErrorPageIsRetried()
    {
        var handler = new ScriptedHandler(
            new Reply(HttpStatusCode.BadGateway, "text/html", PlatformPage),
            new Reply(HttpStatusCode.OK, "application/json", "{\"id\":\"1\"}"));
        using var client = CreateClient(handler);

        var result = await client.GetAsync<TestOrder>("/orders/1");

        result.IsSuccess.ShouldBeTrue();
        result.Value.Id.ShouldBe("1");
        handler.Hits.ShouldBe(2);
    }

    [Fact]
    public async Task AppErrorIsNotRetried()
    {
        var handler = new ScriptedHandler(new Reply(HttpStatusCode.BadGateway, "application/problem+json", AppProblem));
        using var client = CreateClient(handler);

        var result = await client.GetAsync<TestOrder>("/orders/1");

        result.IsFailure.ShouldBeTrue();
        result.Error.Detail.ShouldBe("Upstream failed");
        handler.Hits.ShouldBe(1);
    }

    [Fact]
    public async Task PersistentPlatformErrorFailsNamingThePlatformErrorAndStatus()
    {
        var handler = new ScriptedHandler(new Reply(HttpStatusCode.ServiceUnavailable, "text/html", PlatformPage));
        using var client = CreateClient(handler);

        var exception = await Should.ThrowAsync<InvalidOperationException>(
            () => client.PostAsync<TestOrder>("/orders", new { sku = "A" }));

        exception.Message.ShouldContain("Platform error: HTTP 503");
        handler.Hits.ShouldBe(3);
    }

    [Fact]
    public async Task NonJsonErrorBodyFailsNamingStatusRequestAndBody()
    {
        var handler = new ScriptedHandler(new Reply(HttpStatusCode.InternalServerError, "text/html", "<html>Server Error</html>"));
        using var client = CreateClient(handler);

        var exception = await Should.ThrowAsync<InvalidOperationException>(
            () => client.GetAsync<TestOrder>("/orders/1"));

        exception.Message.ShouldContain("HTTP 500 from GET http://localhost/orders/1");
        exception.Message.ShouldContain("<html>Server Error</html>");
        handler.Hits.ShouldBe(1);
    }
}
