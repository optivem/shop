using Dsl.Core.Scenario.Given;
using Dsl.Port.Given.Steps;
using Driver.Adapter;
using static Dsl.Core.Scenario.ScenarioDefaults;

namespace Dsl.Core.Scenario.Given;

public class GivenPromotion : BaseGiven, IGivenPromotion
{
    private bool _promotionActive;
    private string? _discount;

    public GivenPromotion(GivenStage givenClause) : base(givenClause)
    {
        _promotionActive = DefaultPromotionActive;
        _discount = DefaultPromotionDiscount;
    }

    public GivenPromotion WithActive(bool promotionActive)
    {
        _promotionActive = promotionActive;
        return this;
    }

    IGivenPromotion IGivenPromotion.WithActive(bool promotionActive) => WithActive(promotionActive);

    public GivenPromotion WithDiscount(string? discount)
    {
        _discount = discount;
        return this;
    }

    IGivenPromotion IGivenPromotion.WithDiscount(string? discount) => WithDiscount(discount);

    internal override async Task Execute(UseCaseDsl app)
    {
        (await app.Erp().ReturnsPromotion()
            .WithActive(_promotionActive)
            .WithDiscount(_discount)
            .Execute())
            .ShouldSucceed();
    }
}
