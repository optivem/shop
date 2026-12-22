using System.Net;
using System.Text;

namespace MyCompany.MyShop.Backend.Tests.Support;

/// <summary>
/// The carrier, at the HTTP boundary: answers every call with the scripted status and body, and counts the calls.
/// </summary>
public sealed class StubCarrierHandler : HttpMessageHandler
{
    private HttpStatusCode _status = HttpStatusCode.ServiceUnavailable;
    private string _body = "{}";
    private Func<Task> _duringTheCall = () => Task.CompletedTask;
    private int _calls;

    public int Calls => _calls;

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

    protected override async Task<HttpResponseMessage> SendAsync(HttpRequestMessage request, CancellationToken cancellationToken)
    {
        Interlocked.Increment(ref _calls);
        await _duringTheCall();
        return new HttpResponseMessage(_status) { Content = new StringContent(_body, Encoding.UTF8, "application/json") };
    }
}
