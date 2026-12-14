using Confluent.Kafka;
using Microsoft.Extensions.DependencyInjection.Extensions;

namespace MyCompany.MyShop.Monolith.Core.Outbox;

/// <summary>
/// The publisher of the OrderPlaced event (docs/events/order-placed.md). Orders always write their OrderPlaced row to
/// the outbox; the Kafka handler and the relay are registered only when <c>KAFKA_BOOTSTRAP_SERVERS</c> (or
/// <c>Kafka:BootstrapServers</c>) is set. A stage with no broker registers neither, and its events stay unsent.
/// The producer's timeouts are short so a broker that is down fails the delivery quickly and the relay's backoff
/// takes over.
/// </summary>
public static class OutboxServiceCollectionExtensions
{
    private static readonly TimeSpan SendTimeout = TimeSpan.FromSeconds(10);

    public static IServiceCollection AddOrderPlacedPublishing(this IServiceCollection services, IConfiguration configuration)
    {
        var bootstrapServers = configuration["KAFKA_BOOTSTRAP_SERVERS"];
        if (string.IsNullOrWhiteSpace(bootstrapServers))
        {
            bootstrapServers = configuration["Kafka:BootstrapServers"];
        }
        if (string.IsNullOrWhiteSpace(bootstrapServers))
        {
            return services;
        }

        var settings = configuration.GetSection(OutboxRelaySettings.Section).Get<OutboxRelaySettings>() ?? new OutboxRelaySettings();
        services.AddSingleton(settings);
        services.TryAddSingleton(TimeProvider.System);
        services.AddSingleton<IProducer<string, string>>(_ => new ProducerBuilder<string, string>(new ProducerConfig
        {
            BootstrapServers = bootstrapServers,
            Acks = Acks.All,
            EnableIdempotence = true,
            MessageTimeoutMs = 8000,
            RequestTimeoutMs = 4000,
            SocketTimeoutMs = 5000
        }).Build());
        services.AddSingleton<IOutboxEventHandler>(sp =>
            new OrderPlacedKafkaHandler(sp.GetRequiredService<IProducer<string, string>>(), SendTimeout));
        services.AddSingleton<OutboxRelay>();
        if (settings.Enabled)
        {
            services.AddHostedService<OutboxRelayService>();
        }
        return services;
    }
}
