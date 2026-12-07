using Dsl.Port;
using SystemTests.TestInfrastructure.Configuration;
using Dsl.Core;
using Optivem.Testing;
using Xunit;
using Dsl.Core.Scenario;

namespace SystemTests.Legacy.Mod11.Base;

public abstract class BaseScenarioDslTest : BaseConfigurableTest, IAsyncLifetime
{
    private UseCaseDsl _app = null!;

    /// <summary>The use-case DSL behind the scenarios, for stub-only setup a shared test leaves out.</summary>
    protected UseCaseDsl App => _app;

    public virtual async Task InitializeAsync()
    {
        var configuration = LoadConfiguration();
        _app = new UseCaseDsl(configuration);
        await Task.CompletedTask;
    }

    protected IScenarioDsl Scenario(Channel channel)
    {
        return new ScenarioDsl(channel, _app);
    }

    protected IScenarioDsl Scenario()
    {
        return new ScenarioDsl(null, _app);
    }

    public virtual async Task DisposeAsync()
    {
        if (_app != null)
            await _app.DisposeAsync();
    }
}












