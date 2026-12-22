using System.Collections.Concurrent;
using System.Net;
using System.Text;

namespace MyCompany.MyShop.Backend.Tests.Support;

/// <summary>
/// The carrier, at the HTTP boundary: answers every call with the scripted status and body (a cancel with its own
/// status), and records the calls.
/// </summary>
public sealed class StubCarrierHandler : HttpMessageHandler
{
    private HttpStatusCode _status = HttpStatusCode.ServiceUnavailable;
    private string _body = "{}";
    private Func<Task> _duringTheCall = () => Task.CompletedTask;
    private int _calls;
    private int _timeouts;
    private Func<Task> _duringTheCancel = () => Task.CompletedTask;

    public int Calls => _calls;

    /// <summary>Every call as "METHOD path", and the idempotency key it carried.</summary>
    public ConcurrentQueue<(string Request, string? IdempotencyKey)> Requests { get; } = new();

    public IEnumerable<string> Cancellations =>
        Requests.Select(r => r.Request).Where(r => r.EndsWith("/cancel", StringComparison.Ordinal));

    public HttpStatusCode CancelStatus { get; set; } = HttpStatusCode.OK;

    /// <summary>The next N calls get no answer in time.</summary>
    public void TimesOut(int calls) => _timeouts = calls;

    public void Answers(HttpStatusCode status, string body = "{}")
    {
        _status = status;
        _body = body;
    }

    /// <summary>Creates a shipment with this tracking number.</summary>
    public void Ships(string trackingNumber) =>
        Answers(HttpStatusCode.Created, $$"""{"trackingNumber":"{{trackingNumber}}","orderNumber":"ORD-1","status":"IN_TRANSIT"}""");

    /// <summary>Reports this status for every shipment it is asked about.</summary>
    public void Reports(string shipmentStatus) =>
        Answers(HttpStatusCode.OK, $$"""{"trackingNumber":"TRK-000001","orderNumber":"ORD-1","status":"{{shipmentStatus}}"}""");

    /// <summary>Something else that happens while the carrier is working on its answer.</summary>
    public void Meanwhile(Func<Task> action) => _duringTheCall = action;

    /// <summary>Something else that happens while the carrier is cancelling.</summary>
    public void MeanwhileCancelling(Func<Task> action) => _duringTheCancel = action;

    protected override async Task<HttpResponseMessage> SendAsync(HttpRequestMessage request, CancellationToken cancellationToken)
    {
        Interlocked.Increment(ref _calls);
        var key = request.Headers.TryGetValues("Idempotency-Key", out var values) ? values.Single() : null;
        Requests.Enqueue(($"{request.Method} {request.RequestUri!.AbsolutePath}", key));

        if (request.RequestUri.AbsolutePath.EndsWith("/cancel", StringComparison.Ordinal))
        {
            await _duringTheCancel();
            return new HttpResponseMessage(CancelStatus) { Content = new StringContent("{}", Encoding.UTF8, "application/json") };
        }

        if (Interlocked.Decrement(ref _timeouts) >= 0)
        {
            throw new TaskCanceledException("The request timed out", new TimeoutException());
        }

        await _duringTheCall();
        return new HttpResponseMessage(_status) { Content = new StringContent(_body, Encoding.UTF8, "application/json") };
    }
}
