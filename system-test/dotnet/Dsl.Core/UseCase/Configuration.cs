using Dsl.Port;
using Dsl.Core.Shared;

namespace Dsl.Core;

public class Configuration
{
    private readonly string shopUiBaseUrl;
    private readonly string shopApiBaseUrl;
    private readonly string erpBaseUrl;
    private readonly string taxBaseUrl;
    private readonly string clockBaseUrl;
    private readonly string? keycloakBaseUrl;
    private readonly ExternalSystemMode externalSystemMode;
    private readonly ChannelMode channelMode;
    private readonly string? paymentBaseUrl;
    private readonly string? carrierBaseUrl;
    private readonly string? kafkaBootstrapServers;

    public Configuration(string shopUiBaseUrl, string shopApiBaseUrl, string erpBaseUrl, string taxBaseUrl,
        string clockBaseUrl, string? keycloakBaseUrl, ExternalSystemMode externalSystemMode, ChannelMode channelMode = ChannelMode.Dynamic,
        string? paymentBaseUrl = null, string? carrierBaseUrl = null, string? kafkaBootstrapServers = null)
    {
        this.shopUiBaseUrl = shopUiBaseUrl;
        this.shopApiBaseUrl = shopApiBaseUrl;
        this.erpBaseUrl = erpBaseUrl;
        this.taxBaseUrl = taxBaseUrl;
        this.clockBaseUrl = clockBaseUrl;
        this.keycloakBaseUrl = keycloakBaseUrl;
        this.externalSystemMode = externalSystemMode;
        this.channelMode = channelMode;
        this.paymentBaseUrl = paymentBaseUrl;
        this.carrierBaseUrl = carrierBaseUrl;
        this.kafkaBootstrapServers = kafkaBootstrapServers;
    }

    public string MyShopUiBaseUrl => shopUiBaseUrl;
    public string MyShopApiBaseUrl => shopApiBaseUrl;
    public string ErpBaseUrl => erpBaseUrl;
    public string TaxBaseUrl => taxBaseUrl;
    public string ClockBaseUrl => clockBaseUrl;

    /// <summary>Authentication is opt-in: null means the SUT is unauthenticated and no token is ever requested.</summary>
    public string? KeycloakBaseUrl => keycloakBaseUrl;

    public ExternalSystemMode ExternalSystemMode => externalSystemMode;
    public ChannelMode ChannelMode => channelMode;

    /// <summary>Only the Payment contract tests and the checkout scenarios that stage a payment need it; fail fast if it is missing.</summary>
    public string PaymentBaseUrl => paymentBaseUrl
        ?? throw new InvalidOperationException("Payment base URL is not configured. Set Payment:ApiBaseUrl in the appsettings file or PAYMENT_API_BASE_URL_<MODE>.");

    /// <summary>Only the Carrier contract tests and the scenarios that ship an order need it; fail fast if it is missing.</summary>
    public string CarrierBaseUrl => carrierBaseUrl
        ?? throw new InvalidOperationException("Carrier base URL is not configured. Set Carrier:ApiBaseUrl in the appsettings file or CARRIER_API_BASE_URL_<MODE>.");

    /// <summary>
    /// The stack's Kafka broker as the host reaches it (its EXTERNAL listener), e.g. localhost:9292. Only the tests that
    /// read the order-placed topic need it; fail fast if it is missing.
    /// </summary>
    public string KafkaBootstrapServers => kafkaBootstrapServers
        ?? throw new InvalidOperationException("Kafka bootstrap servers are not configured. Set Kafka:BootstrapServers in the appsettings file or KAFKA_BOOTSTRAP_SERVERS_<MODE>.");
}
