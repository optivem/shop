using Microsoft.AspNetCore.HttpOverrides;
using Microsoft.EntityFrameworkCore;
using MyCompany.MyShop.Backend.Api;
using MyCompany.MyShop.Backend.Api.OpenApi;
using MyCompany.MyShop.Backend.Api.Exception;
using MyCompany.MyShop.Backend.Api.Observability;
using MyCompany.MyShop.Backend.Api.Resilience;
using MyCompany.MyShop.Backend.Api.Security;
using MyCompany.MyShop.Backend.Core.Outbox;
using MyCompany.MyShop.Backend.Core.Services;
using MyCompany.MyShop.Backend.Core.Services.External;
using MyCompany.MyShop.Backend.Data;

var builder = WebApplication.CreateBuilder(args);
// No "Server: Kestrel" header: it only tells a scanner what to aim at.
builder.WebHost.ConfigureKestrel(options => options.AddServerHeader = false);

// With APP_PROFILE=prod (production deploy only), refuse to start on missing or test-default secrets.
ProductionConfigGuard.EnsureSafeForProduction(builder.Configuration);

// Structured JSON logs with trace IDs (always on); OpenTelemetry export only when OTEL_EXPORTER_OTLP_ENDPOINT is set.
builder.AddShopObservability();

// Add services to the container.
builder.Services.AddControllers(options =>
{
    options.Filters.Add<ValidationProblemFilter>();
});
builder.Services.AddHttpClient();

// Configure JSON serialization
builder.Services.Configure<Microsoft.AspNetCore.Http.Json.JsonOptions>(options =>
{
    options.SerializerOptions.Converters.Add(new System.Text.Json.Serialization.JsonStringEnumConverter());
});
builder.Services.Configure<Microsoft.AspNetCore.Mvc.JsonOptions>(options =>
{
    options.JsonSerializerOptions.Converters.Add(new System.Text.Json.Serialization.JsonStringEnumConverter());
});

// Suppress default model validation response
builder.Services.Configure<Microsoft.AspNetCore.Mvc.ApiBehaviorOptions>(options =>
{
    options.SuppressModelStateInvalidFilter = true;
});

// Configure CORS
var allowedOriginsEnv = Environment.GetEnvironmentVariable("ALLOWED_ORIGINS");
var allowedOrigins = allowedOriginsEnv != null
    ? allowedOriginsEnv.Split(',', StringSplitOptions.RemoveEmptyEntries | StringSplitOptions.TrimEntries)
    : builder.Configuration.GetSection("Cors:AllowedOrigins").Get<string[]>() ?? [];

builder.Services.AddCors(options =>
{
    options.AddDefaultPolicy(policy =>
    {
        policy.WithOrigins(allowedOrigins)
              .AllowAnyHeader()
              .AllowAnyMethod();
    });
});

// Configure PostgreSQL
var pgHost = Environment.GetEnvironmentVariable("POSTGRES_DB_HOST") ?? "localhost";
var pgPort = Environment.GetEnvironmentVariable("POSTGRES_DB_PORT") ?? "5432";
var pgName = Environment.GetEnvironmentVariable("POSTGRES_DB_NAME") ?? "app";
var pgUser = Environment.GetEnvironmentVariable("POSTGRES_DB_USER") ?? "app";
var pgPass = Environment.GetEnvironmentVariable("POSTGRES_DB_PASSWORD") ?? "app";
// Pool capped at 10, the default of HikariCP (Java) and node-postgres/TypeORM (TypeScript): every stack shares
// one Neon compute (max_connections 112), and Npgsql's default of 100 per instance exhausted it in the cloud
// acceptance stage (Postgres 53300 -> HTTP 500).
var connectionString = $"Host={pgHost};Port={pgPort};Database={pgName};Username={pgUser};Password={pgPass};Maximum Pool Size=10";
builder.Services.AddDbContext<AppDbContext>(options =>
    options.UseNpgsql(connectionString));

// Register services
// Typed HttpClients for the external systems, each behind timeout + retry + circuit breaker.
builder.Services.AddShopExternalSystemClients(builder.Configuration);
builder.Services.AddScoped<CouponService>();
builder.Services.AddScoped<ShipmentTracker>();
builder.Services.AddScoped<OrderService>();
builder.Services.AddHostedService<IdempotencyKeyPurgeService>();
// OrderPlaced to Kafka through the transactional outbox; only when KAFKA_BOOTSTRAP_SERVERS is set.
builder.Services.AddOrderPlacedPublishing(builder.Configuration);
builder.Services.AddScoped<ProfileService>();
builder.Services.AddScoped<ProductService>();
builder.Services.AddScoped<StatusService>();

// Configure JWT bearer authentication and authorization
builder.Services.AddShopAuthentication();

// Register exception handler
builder.Services.AddExceptionHandler<GlobalExceptionHandler>();
builder.Services.AddProblemDetails();
// Code-first OpenAPI at /v3/api-docs, Swagger UI at /swagger-ui (parity with the Java backends' springdoc).
builder.Services.AddShopOpenApi();
// Public /livez and /readyz probes (the Docker HEALTHCHECK uses /livez).
builder.Services.AddShopHealthProbes();

// TLS ends at the Cloud Run front, so the app only sees http: take the scheme from X-Forwarded-Proto so
// Request.IsHttps (and with it the Secure cookie flags) reflects the original request. Cloud Run's proxy
// addresses are not fixed, so the known proxies and networks are cleared.
builder.Services.Configure<ForwardedHeadersOptions>(options =>
{
    options.ForwardedHeaders = ForwardedHeaders.XForwardedProto;
    options.KnownIPNetworks.Clear();
    options.KnownProxies.Clear();
});

var app = builder.Build();

// Configure the HTTP request pipeline.
app.UseForwardedHeaders();
app.UseShopSecurityHeaders();

app.Use(async (context, next) =>
{
    context.Request.EnableBuffering();
    await next();
});

app.UseExceptionHandler();

app.UseRouting();

app.UseCors();

app.UseAuthentication();
app.UseAuthorization();

app.MapControllers();
app.MapShopOpenApi();
app.MapShopHealthProbes();

await app.RunAsync();
