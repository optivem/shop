using Common;

using Driver.Adapter.Shared.Client.Http;

using Driver.Adapter.Api.Client.Dtos.Errors;

using Driver.Port.Dtos;



namespace Driver.Adapter.Api.Client.Controllers;



public class OrderController

{

    private const string Endpoint = "/api/orders";



    private readonly JsonHttpClient<ProblemDetailResponse> _httpClient;



    public OrderController(JsonHttpClient<ProblemDetailResponse> httpClient)

    {

        _httpClient = httpClient;

    }



    private const string IdempotencyKeyHeader = "Idempotency-Key";

    public Task<Result<PlaceOrderResponse, ProblemDetailResponse>> PlaceOrderAsync(PlaceOrderRequest request)
        => request.IdempotencyKey == null
            ? _httpClient.PostAsync<PlaceOrderResponse>(Endpoint, request)
            : _httpClient.PostAsync<PlaceOrderResponse>(Endpoint, request,
                new Dictionary<string, string> { [IdempotencyKeyHeader] = request.IdempotencyKey });



    public Task<Result<ViewOrderResponse, ProblemDetailResponse>> ViewOrderAsync(string? orderNumber)

        => _httpClient.GetAsync<ViewOrderResponse>($"{Endpoint}/{orderNumber}");



    public Task<Result<BrowseOrderHistoryResponse, ProblemDetailResponse>> BrowseOrderHistoryAsync(string? orderNumber, string? page, string? size, string? customer = null)
        => _httpClient.GetAsync<BrowseOrderHistoryResponse>(Endpoint + QueryString.Of(
            ("orderNumber", string.IsNullOrWhiteSpace(orderNumber) ? null : orderNumber),
            ("page", page),
            ("size", size),
            ("customer", customer)));

    public Task<Result<VoidValue, ProblemDetailResponse>> CancelOrderAsync(string? orderNumber)
        => _httpClient.PostAsync($"{Endpoint}/{orderNumber}/cancel");

    public Task<Result<VoidValue, ProblemDetailResponse>> ShipOrderAsync(string? orderNumber)
        => _httpClient.PostAsync($"{Endpoint}/{orderNumber}/ship");

    public Task<Result<VoidValue, ProblemDetailResponse>> DeliverOrderAsync(string? orderNumber)
        => _httpClient.PostAsync($"{Endpoint}/{orderNumber}/deliver");

}









