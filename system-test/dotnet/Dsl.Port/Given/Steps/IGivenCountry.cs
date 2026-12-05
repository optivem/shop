using Dsl.Port.Given.Steps.Base;

namespace Dsl.Port.Given.Steps;

public interface IGivenCountry : IGivenStep
{
    IGivenCountry WithCode(string country);

    /// <summary>
    /// A country code the system offers as it is (checkout's and the profile's US, DE or GB), staged without an
    /// alias. Every scenario that stages the same code shares its stub, so only one test at a time may use it.
    /// </summary>
    IGivenCountry WithLiteralCode(string country);

    IGivenCountry WithTaxRate(string taxRate);

    IGivenCountry WithTaxRate(decimal taxRate);
}
