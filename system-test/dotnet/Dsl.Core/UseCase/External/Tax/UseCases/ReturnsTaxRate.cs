using Driver.Port.External.Tax;
using Driver.Port.External.Tax.Dtos;
using Driver.Port.External.Tax.Dtos.Error;
using Dsl.Core.External.Tax.UseCases.Base;
using Common;
using Dsl.Core.Shared;

namespace Dsl.Core.External.Tax.UseCases;

public class ReturnsTaxRate : BaseTaxUseCase<VoidValue, VoidVerification>
{
    private string? countryAlias;
    private string? taxRate;
    private bool literal;

    public ReturnsTaxRate(ITaxDriver driver, UseCaseContext context)
        : base(driver, context)
    {
    }

    public ReturnsTaxRate Country(string? countryAlias)
    {
        this.countryAlias = countryAlias;
        literal = false;
        return this;
    }

    /// <summary>A country code used as it is, never resolved as an alias (e.g. checkout's US, DE or GB).</summary>
    public ReturnsTaxRate LiteralCountry(string? country)
    {
        countryAlias = country;
        literal = true;
        return this;
    }

    public ReturnsTaxRate TaxRate(string? taxRate)
    {
        this.taxRate = taxRate;
        return this;
    }

    public ReturnsTaxRate TaxRate(decimal taxRate)
    {
        return TaxRate(taxRate.ToString());
    }

    public override async Task<TaxUseCaseResult<VoidValue, VoidVerification>> Execute()
    {
        var country = literal ? countryAlias : _context.GetParamValueOrLiteral(countryAlias);

        var request = new ReturnsTaxRateRequest
        {
            Country = country,
            TaxRate = taxRate
        };

        var result = await _driver.ReturnsTaxRateAsync(request);

        return new TaxUseCaseResult<VoidValue, VoidVerification>(
            result,
            _context,
            (response, ctx) => new VoidVerification(response, ctx));
    }
}
