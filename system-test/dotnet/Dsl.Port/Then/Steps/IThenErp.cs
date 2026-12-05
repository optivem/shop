using System.Runtime.CompilerServices;

namespace Dsl.Port.Then.Steps;

public interface IThenErp
{
    /// <summary>Every ERP call fails: asking the ERP for its product list gets an error instead of the products.</summary>
    IThenErp IsUnavailable();

    IThenClock Clock();

    IThenProduct Product(string skuAlias);

    IThenProducts Products();

    IThenCountry Country(string countryAlias);

    TaskAwaiter GetAwaiter();
}
